package net.liqidator.app.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A browser without JavaScript: keeps cookies, follows redirects inside Keycloak and
 * submits forms. It stops at the redirect back to the app.
 */
class Browser {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private final Map<String, String> cookies = new LinkedHashMap<>();

	private final String appUrl;

	private URI address;

	private HttpResponse<String> response;

	private long lastRequestNanos;

	Browser(String appUrl) {
		this.appUrl = appUrl;
	}

	Browser open(String url) {
		return send(HttpRequest.newBuilder(URI.create(url)).GET());
	}

	/** Follows the link with this text. */
	Browser click(String text) {
		return open(resolve(find("<a [^>]*href=\"([^\"]+)\"[^>]*>\\s*" + Pattern.quote(text))));
	}

	/** Submits the first form whose html contains the text, with these fields. */
	Browser submit(String marker, Map<String, String> fields) {
		var forms = Pattern.compile("<form.*?</form>", Pattern.DOTALL).matcher(page());
		while (forms.find()) {
			if (forms.group().contains(marker)) {
				var action = Pattern.compile("action=\"([^\"]+)\"").matcher(forms.group());
				if (!action.find()) {
					throw new AssertionError("the form has no address");
				}
				var body = fields.entrySet()
					.stream()
					.map(field -> encode(field.getKey()) + "=" + encode(field.getValue()))
					.collect(Collectors.joining("&"));
				return send(HttpRequest.newBuilder(URI.create(resolve(action.group(1))))
					.header("Content-Type", "application/x-www-form-urlencoded")
					.POST(BodyPublishers.ofString(body)));
			}
		}
		throw new AssertionError("no form with '" + marker + "' in:\n" + text());
	}

	private Browser send(HttpRequest.Builder request) {
		if (!cookies.isEmpty()) {
			request.header("Cookie",
					cookies.entrySet()
						.stream()
						.map(c -> c.getKey() + "=" + c.getValue())
						.collect(Collectors.joining("; ")));
		}
		var built = request.build();
		var start = System.nanoTime();
		try {
			response = HTTP.send(built, BodyHandlers.ofString());
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
		lastRequestNanos = System.nanoTime() - start;
		address = built.uri();
		for (var cookie : response.headers().allValues("set-cookie")) {
			var pair = cookie.split(";", 2)[0].split("=", 2);
			if (cookie.contains("Max-Age=0")) {
				cookies.remove(pair[0]);
			}
			else {
				cookies.put(pair[0], pair[1]);
			}
		}
		var target = response.headers().firstValue("location").map(this::resolve);
		if (target.isPresent()) {
			if (isApp(target.get())) {
				address = URI.create(target.get());
				return this;
			}
			return open(target.get());
		}
		return this;
	}

	private boolean isApp(String url) {
		return url.startsWith(appUrl) || url.contains("/account/?") || url.contains("/account?");
	}

	boolean isBackInTheApp() {
		return isApp(address.toString());
	}

	String parameter(String name) {
		var match = Pattern.compile("[?&#]" + name + "=([^&]+)").matcher(address.toString());
		return match.find() ? match.group(1) : null;
	}

	URI address() {
		return address;
	}

	HttpResponse<String> response() {
		return response;
	}

	double lastRequestMillis() {
		return lastRequestNanos / 1e6;
	}

	String page() {
		return response.body();
	}

	/** What a person can read, roughly. */
	String text() {
		return address + "\n"
				+ unescape(page().replaceAll("(?s)<(script|style|head)\\b.*?</\\1>", " ").replaceAll("<[^>]+>", " "))
					.replaceAll("\\s+", " ");
	}

	String find(String regex) {
		var match = Pattern.compile(regex, Pattern.DOTALL).matcher(page());
		if (!match.find()) {
			throw new AssertionError("no " + regex + " in:\n" + text());
		}
		return unescape(match.group(1));
	}

	private String resolve(String url) {
		return ((address == null) ? URI.create(unescape(url)) : address.resolve(unescape(url))).toString();
	}

	static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static String unescape(String html) {
		return html.replace("&quot;", "\"")
			.replace("&#39;", "'")
			.replace("&#x2F;", "/")
			.replace("&#61;", "=")
			.replace("&amp;", "&");
	}

}
