package net.liqidator.app.keycloak;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BUSINESS/IDENTITY-005 against our Keycloak image with the local realm and a real mail
 * server. Creating a passkey needs a browser: {@code frontend/web/e2e/passkeys.e2e.ts}.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class KeycloakTest {

	private static final String APP = "http://localhost:4200/";

	private static final String CALLBACK = APP + "login/oauth2/code/keycloak";

	private static final String SECRET = "test-client-secret";

	private static final String TEST_USER_PASSWORD = "test-user-password-1";

	private static final String PASSWORD = "a-Quite-uncommon-1";

	private static final String BORN = "1990-05-06";

	private static final String LOST_LINK = "Forgot password or lost passkey?";

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private static final Network NETWORK = Network.newNetwork();

	private static final GenericContainer<?> MAILPIT = new GenericContainer<>(
			"axllent/mailpit@sha256:1f1a10999bb1ff72519f4d2693b1e08d878dd90f3beeb6abb5ecf1889f960721")
		.withNetwork(NETWORK)
		.withNetworkAliases("mailpit")
		.withEnv("MP_ENABLE_CHAOS", "true")
		.withExposedPorts(8025);

	private static final GenericContainer<?> KEYCLOAK = new GenericContainer<>(System.getProperty("keycloak.image"))
		.withNetwork(NETWORK)
		.withExposedPorts(8080)
		.withEnv(Map.of("KC_BOOTSTRAP_ADMIN_USERNAME", "admin", "KC_BOOTSTRAP_ADMIN_PASSWORD", "admin",
				"LIQIDATOR_BFF_CLIENT_SECRET", SECRET, "LIQIDATOR_TEST_USER_PASSWORD", TEST_USER_PASSWORD))
		.withCopyFileToContainer(MountableFile.forHostPath(Path.of(System.getProperty("keycloak.realm")), 0644),
				"/opt/keycloak/data/import/realm-liqidator.json")
		.withCommand("start-dev", "--import-realm")
		.waitingFor(Wait.forHttp("/realms/liqidator").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));

	/**
	 * Registered first and again last, because the limit between two emails is a minute.
	 */
	private static final String TWICE = address("twice");

	private static final String REFUSED = address("refused");

	private static Browser refused;

	private static Instant refusedAt;

	private static String firstLink;

	private static Instant firstEmailAt;

	@BeforeAll
	static void start() throws Exception {
		MAILPIT.start();
		KEYCLOAK.start();
		register(TWICE, "Mallory", "1980-01-01");
		firstEmailAt = Instant.now();
		firstLink = link(TWICE, 1);
	}

	@AfterAll
	static void stop() {
		KEYCLOAK.stop();
		MAILPIT.stop();
		NETWORK.close();
	}

	@Test
	@Order(1)
	void theExtensionIsBuiltForTheVersionOfTheImage() throws Exception {
		assertThat(KEYCLOAK.execInContainer("/opt/keycloak/bin/kc.sh", "--version").getStdout())
			.contains("Keycloak " + System.getProperty("keycloak.version"));
	}

	@Test
	@Order(2)
	void aRefusedEmailChangesNothingForThePerson() throws Exception {
		var expected = answer(register(address("new"), "Ada", BORN));
		var email = REFUSED;
		recipientsFail(100);
		try {
			refused = register(email, "Ada", BORN);
			refusedAt = Instant.now();
			assertThat(answer(refused)).isEqualTo(expected);
			await(() -> KEYCLOAK.getLogs().contains("An account email was not sent"));
		}
		finally {
			recipientsFail(0);
		}
		assertThat(KEYCLOAK.getLogs()).contains("KC-SERVICES0029").doesNotContain(email);
	}

	@Test
	@Order(2)
	void aPersonRegistersWithAPassword() throws Exception {
		var email = address("ada");
		var browser = register(email.toUpperCase(), "Eve", "1980-01-01");
		assertThat(browser.text()).contains("Check your email", email);

		browser.open(link(email, 1));
		assertThat(browser.text()).contains("Are these your details?", email);
		assertThat(browser.page()).contains("type=\"date\"", "value=\"1980-01-01\"").doesNotContain("name=\"email\"");

		// The owner corrects what somebody else may have typed. The address stays.
		confirm(browser, "", BORN);
		assertThat(browser.text()).contains("Are these your details?");
		browser.submit("birthdate", Map.of("firstName", "Ada", "lastName", "Lovelace", "birthdate", BORN, "email",
				"other@example.com", "username", "other@example.com"));
		assertThat(browser.text()).contains("How do you want to log in?");
		assertThat(browser.page()).doesNotContain("value=\"finish\"");
		browser.submit("create-passkey", Map.of("choice", "finish"));
		assertThat(browser.text()).as("nothing to log in with yet").contains("How do you want to log in?");

		browser.submit("create-passkey", Map.of("choice", "password"));
		browser.submit("name=\"back\"", Map.of("back", "true"));
		setPassword(browser, "short");
		assertThat(browser.text()).contains("minimum length 12");
		browser.submit("password-new", passwords("administrator"));
		assertThat(browser.text()).as("a common password").contains("This password is too common.");
		browser.submit("password-new", passwords(PASSWORD));
		browser.submit("finish", Map.of("choice", "finish"));

		assertThat(browser.isBackInTheApp()).as(browser.text()).isTrue();
		assertThat(accessToken(browser)).contains("\"email\":\"" + email + "\"", "\"email_verified\":true",
				"\"given_name\":\"Ada\"", "\"family_name\":\"Lovelace\"", "\"birthdate\":\"" + BORN + "\"");
		assertThat(login(email, PASSWORD).isBackInTheApp()).isTrue();
	}

	@Test
	@Order(3)
	void theFormRefusesWhatIsWrong() {
		var email = address("wrong");
		for (var born : new String[] { "", "1899-12-31", LocalDate.now().plusDays(2).toString(), "1990-02-30" }) {
			assertThat(register(email, "Ada", born).text()).as("born %s", born).contains("Date of birth");
		}
		assertThat(register("not-an-address", "Ada", BORN).text()).contains("Invalid email address");
		assertThat(register(email, "", BORN).text()).contains("Date of birth");
		assertThat(account(email)).isEqualTo("[]");
	}

	@Test
	@Order(4)
	void aKnownAddressGetsTheSameAnswer() throws Exception {
		var known = seeded("known", "\"emailVerified\":true");
		var limited = address("limited");
		register(limited, "Ada", BORN);

		var expected = answer(register(address("new"), "Ada", BORN));
		assertThat(answer(register(known, "Ada", BORN))).isEqualTo(expected);
		assertThat(answer(register(limited, "Ada", BORN))).isEqualTo(expected);
		assertThat(mails(known, 1)).contains("You already have an account");

		var again = answer(sendAgain(register(address("new"), "Ada", BORN)));
		assertThat(answer(sendAgain(register(known, "Ada", BORN)))).isEqualTo(again);

		// The registration just now must not hold back the recovery.
		var nobody = answer(recover(address("nobody")));
		assertThat(answer(recover(known))).isEqualTo(nobody);
		assertThat(link(known, 2)).contains("action-token");
		assertThat(answer(recover(known))).as("limited").isEqualTo(nobody);
	}

	@Test
	@Order(5)
	void theDurationDoesNotRevealAnAccount() throws Exception {
		var known = new ArrayList<String>();
		for (var i = 0; i < 4; i++) {
			known.add(seeded("timing" + i, "\"emailVerified\":true"));
		}
		for (var clients : new int[] { 1, 8 }) {
			var times = new TreeMap<String, List<Double>>();
			List.of("register known", "register new", "recover known", "recover new")
				.forEach(kind -> times.put(kind, java.util.Collections.synchronizedList(new ArrayList<>())));
			inParallel(clients, client -> {
				for (var i = 0; i < 160 / clients; i++) {
					var isKnown = i % 2 == 0;
					var email = isKnown ? known.get((client + i / 2) % known.size()) : address("timing");
					var suffix = isKnown ? "known" : "new";
					times.get("register " + suffix).add(register(email, "Ada", BORN).lastRequestMillis());
					times.get("recover " + suffix).add(recover(email).lastRequestMillis());
				}
				return null;
			});
			for (var kind : new String[] { "register", "recover" }) {
				var knownMillis = median(times.get(kind + " known"));
				var newMillis = median(times.get(kind + " new"));
				System.out.printf("TIMING %d clients, %s: known %.1f ms, new %.1f ms%n", clients, kind, knownMillis,
						newMillis);
				assertThat(Math.abs(knownMillis - newMillis)).as("%s with %d clients", kind, clients)
					.isLessThan(Math.max(5, 0.25 * newMillis));
			}
		}
	}

	@Test
	@Order(6)
	void recoveryEndsOtherSessionsAndOffersOldPasskeysForRemoval() throws Exception {
		var email = seeded("lost", "\"emailVerified\":true,\"credentials\":[" + password(PASSWORD) + ","
				+ passkey("Old phone") + "," + passkey("Laptop") + "]");
		var elsewhere = login(email, PASSWORD);
		assertThat(elsewhere.isBackInTheApp()).isTrue();
		var refreshToken = tokens(elsewhere, "refresh_token");

		var browser = recover(email);
		var link = link(email, 1);
		browser.open(link);
		assertThat(browser.text()).contains("How do you want to log in?", "Old phone", "Laptop", "Password")
			.doesNotContain("Are these your details?");
		assertThat(browser.page()).as("old methods are not enough").doesNotContain("value=\"finish\"");
		browser.submit("create-passkey", Map.of("choice", "finish"));
		assertThat(browser.isBackInTheApp()).isFalse();

		// Nothing can be removed before there is a new method, also not by a forged form.
		assertThat(browser.page()).doesNotContain("name=\"remove\"");
		var oldPhone = match("\"id\":\"([^\"]+)\"[^}]*\"userLabel\":\"Old phone\"",
				admin("GET", "/users/" + match("\"id\":\"([^\"]+)\"", account(email)) + "/credentials", null));
		browser.submit("create-passkey", Map.of("remove", oldPhone));
		assertThat(browser.text()).contains("Old phone", "Laptop");
		setPassword(browser, "another-Uncommon-2");

		// Everything is safe already, even if the person leaves now.
		assertThat(elsewhere.open(authUrl("&prompt=none")).parameter("error")).isEqualTo("login_required");
		assertThat(refresh(refreshToken)).isEqualTo(400);
		assertThat(login(email, PASSWORD).text()).contains("Wrong email or password.");
		assertThat(new Browser(APP).open(link).text()).as("the link again").contains("already used or is too old");

		browser.submit("create-passkey", Map.of("remove", browser.find("name=\"remove\" value=\"([^\"]+)\"")));
		assertThat(browser.text()).doesNotContain("Old phone").contains("Laptop");
		browser.submit("finish", Map.of("choice", "finish"));
		assertThat(browser.isBackInTheApp()).as(browser.text()).isTrue();

	}

	@Test
	@Order(7)
	void anUnfinishedAccountContinuesWithRecoveryInAnotherBrowser() throws Exception {
		var email = address("halfway");
		var left = register(email, "Ada", BORN).open(link(email, 1));
		assertThat(left.text()).contains("Are these your details?");

		// The address is proven now, so a stranger's registration changes nothing.
		register(email, "Mallory", "1980-01-01");

		recover(email);
		var browser = new Browser(APP).open(link(email, 2));
		assertThat(browser.text()).contains("Are these your details?");
		assertThat(browser.page()).contains("value=\"Ada\"").doesNotContain("Mallory");
		confirm(browser, "Ada", BORN);
		setPassword(browser, PASSWORD);
		browser.submit("finish", Map.of("choice", "finish"));

		assertThat(login(email, PASSWORD).isBackInTheApp()).isTrue();
	}

	@Test
	@Order(8)
	void aUsedVerificationLinkCannotRecoverAnAccount() throws Exception {
		var email = finished("used-link");
		var stranger = new Browser(APP).open(link(email, 1));
		if (stranger.page().contains("action-token")) {
			stranger.open(stranger.find("href=\"([^\"]*action-token[^\"]*)\""));
		}
		var tab = stranger.find("tab_id=([\\w-]+)");

		stranger.open(url("/realms/liqidator/login-actions/reset-credentials?client_id=liqidator-bff&tab_id=" + tab));

		assertThat(stranger.text()).contains("Get back into your account").doesNotContain("How do you want to log in?");
	}

	@Test
	@Order(8)
	void aRecoveryLinkOpenInTwoBrowsersWorksInOne() throws Exception {
		var email = finished("two-browsers");
		recover(email);
		var link = link(email, 2);
		var slow = new Browser(APP).open(link);
		var typing = new Browser(APP).open(link).submit("create-passkey", Map.of("choice", "password"));
		var fast = new Browser(APP).open(link);
		// Both are still open and working before the first one uses the link.
		assertThat(typing.page()).contains("password-new");
		assertThat(slow.submit("create-passkey", Map.of("choice", "")).text()).contains("How do you want to log in?");

		setPassword(fast, "another-Uncommon-2");

		assertThat(slow.submit("create-passkey", Map.of("choice", "password")).text())
			.contains("This page is no longer valid.");
		assertThat(typing.submit("password-new", passwords("a-Strangers-word-3")).text())
			.contains("This page is no longer valid.");
		fast.submit("finish", Map.of("choice", "finish"));
		assertThat(fast.text()).contains("Your account has been updated");
		assertThat(login(email, "another-Uncommon-2").isBackInTheApp()).isTrue();
	}

	@Test
	@Order(8)
	void anOutdatedLinkSaysWhatToDo() throws Exception {
		var email = seeded("outdated", "\"emailVerified\":true");
		var lifespan = "{\"attributes\":{\"actionTokenGeneratedByUserLifespan.reset-credentials\":\"%s\"}}";
		admin("PUT", "", lifespan.formatted("1"));
		try {
			recover(email);
			var link = link(email, 1);
			Thread.sleep(2000);
			assertThat(new Browser(APP).open(link).text()).contains("already used or is too old");
		}
		finally {
			admin("PUT", "", lifespan.formatted("900"));
		}
	}

	@Test
	@Order(8)
	void theLinkOfARegistrationWorksInAnotherBrowser() throws Exception {
		var email = address("other-browser");
		register(email, "Ada", BORN);

		var browser = new Browser(APP).open(link(email, 1));
		browser.open(browser.find("href=\"([^\"]*action-token[^\"]*)\""));
		confirm(browser, "Ada", BORN);
		setPassword(browser, PASSWORD);
		browser.submit("finish", Map.of("choice", "finish"));

		assertThat(browser.isBackInTheApp()).isFalse();
		assertThat(login(email, PASSWORD).isBackInTheApp()).isTrue();
	}

	@Test
	@Order(9)
	void theProfileCannotBeChangedLater() throws Exception {
		var email = finished("fixed");
		var browser = login(email, PASSWORD);

		for (var action : new String[] { "UPDATE_PROFILE", "UPDATE_EMAIL", "VERIFY_PROFILE", ChooseLoginMethods.ID }) {
			browser.open(authUrl("&kc_action=" + action));
			assertThat(browser.isBackInTheApp()).as(action + browser.text()).isTrue();
			assertThat(browser.parameter("kc_action_status")).as(action).isEqualTo("error");
		}
		var token = accountToken(browser);
		var change = "{\"firstName\":\"Eve\",\"lastName\":\"L\",\"email\":\"" + email
				+ "\",\"attributes\":{\"birthdate\":[\"2000-01-01\"]}}";
		assertThat(api("POST", "/realms/liqidator/account/", token, change).statusCode()).isEqualTo(403);
		assertThat(account(email)).contains("\"Ada\"", BORN);
	}

	@Test
	@Order(10)
	void theLastPasskeyCannotBeRemoved() throws Exception {
		// The person logs in with a password, which is then taken away behind their back.
		var email = seeded("guard",
				"\"emailVerified\":true,\"credentials\":[" + password(PASSWORD) + "," + passkey("Only one") + "]");
		var browser = login(email, PASSWORD);
		var token = accountToken(browser);
		var userId = match("\"id\":\"([^\"]+)\"", account(email));
		var credentials = admin("GET", "/users/" + userId + "/credentials", null);
		var passwordId = match("\"id\":\"([^\"]+)\",\"type\":\"password\"", credentials);
		var passkeyId = match("\"id\":\"([^\"]+)\",\"type\":\"webauthn-passwordless\"", credentials);
		assertThat(removable(token)).isTrue();

		admin("DELETE", "/users/" + userId + "/credentials/" + passwordId, null);

		assertThat(removable(token)).isFalse();
		browser.open(authUrl("&kc_action=delete_credential:" + passkeyId));
		browser.submit("kc-accept", Map.of("accept", "true"));
		assertThat(browser.text()).contains("Credential type cannot be removed");
		assertThat(api("DELETE", "/realms/liqidator/account/credentials/" + passkeyId, token, null).statusCode())
			.isGreaterThanOrEqualTo(400);
		assertThat(admin("GET", "/users/" + userId + "/credentials", null)).contains(passkeyId);
	}

	@Test
	@Order(11)
	void accountsWithoutDateOfBirthLogIn() throws Exception {
		var browser = login("tester", TEST_USER_PASSWORD);
		assertThat(browser.isBackInTheApp()).isTrue();
		assertThat(api("GET", "/realms/liqidator/account/credentials", accountToken(browser), null).statusCode())
			.isEqualTo(200);
	}

	@Test
	@Order(12)
	void aLoginWithoutAVerifiedEmailVerifiesItFirst() throws Exception {
		var browser = login("newcomer", TEST_USER_PASSWORD);
		assertThat(browser.isBackInTheApp()).isFalse();

		browser.open(link("newcomer@example.com", 1));

		assertThat(browser.isBackInTheApp()).as(browser.text()).isTrue();
	}

	@Test
	@Order(13)
	void aHangingMailServerDoesNotHoldUpThePerson() throws Exception {
		var expected = answer(register(address("new"), "Ada", BORN));
		var email = address("hanging");
		var docker = MAILPIT.getDockerClient();
		docker.pauseContainerCmd(MAILPIT.getContainerId()).exec();
		try {
			var browser = register(email, "Ada", BORN);
			assertThat(answer(browser)).isEqualTo(expected);
			assertThat(browser.lastRequestMillis()).isLessThan(1000);
		}
		finally {
			docker.unpauseContainerCmd(MAILPIT.getContainerId()).exec();
		}
		assertThat(link(email, 1)).contains("action-token");
	}

	@Test
	@Order(14)
	void parallelRegistrationsGiveOneAccountAndOneEmail() throws Exception {
		var email = address("parallel");
		inParallel(8, client -> register(email, "Ada" + client, BORN));
		mails(email, 1);
		Thread.sleep(1000);
		assertThat(mails(email, 1).split("\"ID\"")).hasSize(2);
		assertThat(account(email).split("\"username\"")).hasSize(2);
	}

	@Test
	@Order(98)
	void aSecondRegistrationTakesOverTheDetailsAndKeepsTheFirstLink() throws Exception {
		Thread.sleep(Math.max(0, 62_000 - Duration.between(firstEmailAt, Instant.now()).toMillis()));
		var browser = register(TWICE, "Ada", BORN);
		var secondLink = link(TWICE, 2);
		assertThat(secondLink).isNotEqualTo(firstLink);

		var owner = new Browser(APP).open(firstLink);
		owner.open(owner.find("href=\"([^\"]*action-token[^\"]*)\""));
		assertThat(owner.page()).contains("value=\"Ada\"", BORN).doesNotContain("Mallory");
		confirm(owner, "Ada", BORN);
		setPassword(owner, PASSWORD);
		owner.submit("finish", Map.of("choice", "finish"));

		assertThat(browser.open(secondLink).text()).contains("has been verified already");
		assertThat(login(TWICE, PASSWORD).isBackInTheApp()).isTrue();
	}

	@Test
	@Order(98)
	void sendAgainWorksAfterAFailedEmail() throws Exception {
		Thread.sleep(Math.max(0, 62_000 - Duration.between(refusedAt, Instant.now()).toMillis()));
		sendAgain(refused);
		assertThat(refused.open(link(REFUSED, 1)).text()).contains("Are these your details?");
	}

	@Test
	@Order(99)
	void noPersonalDataIsLogged() {
		assertThat(admin("GET", "/events", null)).isEqualTo("[]");
		login(address("unknown"), "a-wrong-password-1");
		assertThat(KEYCLOAK.getLogs().lines())
			.filteredOn(line -> line.contains("@example.com") || line.contains(BORN) || line.contains("Lovelace"))
			.isEmpty();
	}

	private static String address(String name) {
		return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}

	private static String url(String path) {
		return "http://localhost:" + KEYCLOAK.getMappedPort(8080) + path;
	}

	private static String authUrl(String more) {
		return url(
				"/realms/liqidator/protocol/openid-connect/auth?client_id=liqidator-bff&response_type=code&scope=openid&state=x&redirect_uri="
						+ Browser.encode(CALLBACK) + more);
	}

	private static Browser register(String email, String firstName, String born) {
		return new Browser(APP).open(authUrl(""))
			.click("Register")
			.submit("birthdate",
					Map.of("email", email, "firstName", firstName, "lastName", "Lovelace", "birthdate", born));
	}

	private static Browser recover(String email) {
		return new Browser(APP).open(authUrl("")).click(LOST_LINK).submit("username", Map.of("username", email));
	}

	private static Browser sendAgain(Browser browser) {
		return browser.submit("send-again", Map.of());
	}

	private static Browser login(String name, String password) {
		return new Browser(APP).open(authUrl("")).submit("kc-login", Map.of("username", name, "password", password));
	}

	private static void confirm(Browser browser, String firstName, String born) {
		browser.submit("birthdate", Map.of("firstName", firstName, "lastName", "Lovelace", "birthdate", born));
	}

	private static void setPassword(Browser browser, String password) {
		browser.submit("create-passkey", Map.of("choice", "password"));
		browser.submit("password-new", passwords(password));
	}

	private static Map<String, String> passwords(String password) {
		return Map.of("password-new", password, "password-confirm", password);
	}

	/** An account that was registered through the pages. */
	private static String finished(String name) throws Exception {
		var email = address(name);
		var browser = register(email, "Ada", BORN).open(link(email, 1));
		confirm(browser, "Ada", BORN);
		setPassword(browser, PASSWORD);
		browser.submit("finish", Map.of("choice", "finish"));
		assertThat(browser.isBackInTheApp()).as(browser.text()).isTrue();
		return email;
	}

	/** An account the administrator creates, for what the pages cannot set up here. */
	private static String seeded(String name, String more) throws Exception {
		var email = address(name);
		admin("POST", "/users", "{\"username\":\"" + email + "\",\"email\":\"" + email
				+ "\",\"enabled\":true,\"firstName\":\"Ada\",\"lastName\":\"Lovelace\"," + more + "}");
		assertThat(account(email)).contains(email);
		return email;
	}

	private static String password(String value) {
		return "{\"type\":\"password\",\"value\":\"" + value + "\",\"temporary\":false}";
	}

	private static String passkey(String name) {
		return "{\"type\":\"webauthn-passwordless\",\"userLabel\":\"" + name
				+ "\",\"secretData\":\"{}\",\"credentialData\":\"{\\\"aaguid\\\":\\\"" + UUID.randomUUID()
				+ "\\\",\\\"credentialId\\\":\\\"" + UUID.randomUUID().toString().replace("-", "")
				+ "\\\",\\\"counter\\\":0,\\\"credentialPublicKey\\\":\\\"AAAA\\\"}\"}";
	}

	/**
	 * Everything a client can see of an answer, without what is random in every one.
	 */
	private static String answer(Browser browser) {
		var response = browser.response();
		var page = browser.page()
			.replaceAll("[\\w.-]+@example\\.com", "ADDRESS")
			.replaceAll("(session_code|tab_id|client_data|execution|code)=[^\"&]+", "$1=")
			.replaceAll("\"[\\w-]{20,}(\\.[\\w-]+)*\"", "\"RANDOM\"");
		return response.statusCode() + " " + browser.address().getPath() + " "
				+ new TreeSet<>(response.headers().map().keySet()) + "\n" + page;
	}

	private static String mails(String to, int count) throws Exception {
		var query = "/api/v1/search?query=" + Browser.encode("to:\"" + to + "\"");
		var found = new String[1];
		await(() -> {
			found[0] = mailpit("GET", query, null);
			return found[0].split("\"ID\"").length > count;
		});
		return found[0];
	}

	/** The link in the newest email to this address, once that many have arrived. */
	private static String link(String to, int count) throws Exception {
		var id = match("\"ID\":\"([^\"]+)\"", mails(to, count));
		return match("(http[^\\s\"\\\\]+action-token[^\\s\"\\\\]+)",
				mailpit("GET", "/api/v1/message/" + id, null).replace("\\u0026", "&"));
	}

	private static void recipientsFail(int probability) {
		mailpit("PUT", "/api/v1/chaos", "{\"Recipient\":{\"ErrorCode\":550,\"Probability\":" + probability + "}}");
	}

	private static String mailpit(String method, String path, String body) {
		return http(method, "http://localhost:" + MAILPIT.getMappedPort(8025) + path, null, body).body();
	}

	private static String tokens(Browser browser, String kind) {
		var answer = form("liqidator", Map.of("grant_type", "authorization_code", "code", browser.parameter("code"),
				"redirect_uri", CALLBACK, "client_id", "liqidator-bff", "client_secret", SECRET));
		return match("\"" + kind + "\":\"([^\"]+)\"", answer.body());
	}

	private static String accessToken(Browser browser) {
		return new String(Base64.getUrlDecoder().decode(tokens(browser, "access_token").split("\\.")[1]),
				StandardCharsets.UTF_8);
	}

	private static int refresh(String token) {
		return form("liqidator", Map.of("grant_type", "refresh_token", "refresh_token", token, "client_id",
				"liqidator-bff", "client_secret", SECRET))
			.statusCode();
	}

	/** The token Keycloak's own account pages work with. */
	private static String accountToken(Browser browser) throws Exception {
		var verifier = "v".repeat(43);
		var challenge = Base64.getUrlEncoder()
			.withoutPadding()
			.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.UTF_8)));
		var account = url("/realms/liqidator/account/");
		browser.open(url(
				"/realms/liqidator/protocol/openid-connect/auth?client_id=account-console&response_type=code&scope=openid&state=x&code_challenge_method=S256&code_challenge="
						+ challenge + "&redirect_uri=" + Browser.encode(account)));
		return match("\"access_token\":\"([^\"]+)\"",
				form("liqidator", Map.of("grant_type", "authorization_code", "code", browser.parameter("code"),
						"redirect_uri", account, "client_id", "account-console", "code_verifier", verifier))
					.body());
	}

	private static boolean removable(String token) {
		var types = api("GET", "/realms/liqidator/account/credentials", token, null).body();
		return Boolean.parseBoolean(match("\"type\":\"webauthn-passwordless\".*?\"removeable\":(true|false)", types));
	}

	private static java.net.http.HttpResponse<String> form(String realm, Map<String, String> fields) {
		var body = new StringBuilder();
		fields.forEach((name, value) -> body.append(name).append('=').append(Browser.encode(value)).append('&'));
		return http("FORM", url("/realms/" + realm + "/protocol/openid-connect/token"), null, body.toString());
	}

	private static java.net.http.HttpResponse<String> api(String method, String path, String token, String body) {
		return http(method, url(path), token, body);
	}

	private static String admin(String method, String path, String body) {
		var token = match("\"access_token\":\"([^\"]+)\"", form("master",
				Map.of("grant_type", "password", "client_id", "admin-cli", "username", "admin", "password", "admin"))
			.body());
		var response = http(method, url("/admin/realms/liqidator" + path), token, body);
		assertThat(response.statusCode()).as(response.body()).isLessThan(300);
		return response.body();
	}

	private static String account(String email) {
		return admin("GET", "/users?exact=true&email=" + Browser.encode(email), null);
	}

	private static java.net.http.HttpResponse<String> http(String method, String url, String token, String body) {
		var isForm = "FORM".equals(method);
		var request = HttpRequest.newBuilder(URI.create(url))
			.header("Content-Type", isForm ? "application/x-www-form-urlencoded" : "application/json")
			.header("Accept", "application/json")
			.method(isForm ? "POST" : method, (body != null) ? BodyPublishers.ofString(body) : BodyPublishers.noBody());
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		try {
			return HTTP.send(request.build(), BodyHandlers.ofString());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static String match(String regex, String text) {
		var match = Pattern.compile(regex, Pattern.DOTALL).matcher(text);
		assertThat(match.find()).as("%s in %s", regex, text).isTrue();
		return match.group(1);
	}

	private static double median(List<Double> values) {
		return values.stream().sorted().skip(values.size() / 2).findFirst().orElseThrow();
	}

	private interface Client<T> {

		T run(int number) throws Exception;

	}

	private static <T> void inParallel(int clients, Client<T> client) throws Exception {
		var calls = new ArrayList<Callable<T>>();
		for (var i = 0; i < clients; i++) {
			var number = i;
			calls.add(() -> client.run(number));
		}
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (var result : executor.invokeAll(calls)) {
				result.get();
			}
		}
	}

	private static void await(BooleanSupplier condition) throws InterruptedException {
		var end = Instant.now().plusSeconds(20);
		while (!condition.getAsBoolean()) {
			assertThat(Instant.now()).as("waited too long").isBefore(end);
			Thread.sleep(100);
		}
	}

}
