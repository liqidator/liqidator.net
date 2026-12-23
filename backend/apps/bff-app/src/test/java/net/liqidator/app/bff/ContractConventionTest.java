package net.liqidator.app.bff;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The names and shapes of ARCHITECTURE-014 that the linter cannot express: what follows
 * from a path.
 */
class ContractConventionTest {

	private static final Path CONTRACTS = Path.of("../../../contracts/external");

	private static final String PAGE = "/api/things/v1/pages/thing-list";

	private static final String ACTION = PAGE + "/actions/thingAdded";

	@Test
	void validFixtureHasNoViolations() {
		assertThat(violations(fixture())).isEmpty();
	}

	@Test
	void operationIdMustMatchThePath() {
		var api = fixture();
		api.getPaths().get(PAGE).getGet().setOperationId("listThings");

		assertThat(violations(api)).containsExactly("GET " + PAGE + ": operationId must be thingListPage");
	}

	@Test
	void schemaNameMustMatchTheOperation() {
		var api = fixture();
		api.getPaths()
			.get(ACTION)
			.getPost()
			.getRequestBody()
			.getContent()
			.get("application/json")
			.getSchema()
			.set$ref("#/components/schemas/ThingRequest");

		assertThat(violations(api))
			.containsExactly("POST " + ACTION + ": request schema must be ThingListThingAddedRequest");
	}

	@Test
	void idPropertyMustReferenceImmutableIdentifier() {
		var api = fixture();
		api.getComponents()
			.getSchemas()
			.get("ThingListThingAddedRequest")
			.addProperty("thingId", new Schema<>().types(Set.of("string")));

		assertThat(violations(api))
			.containsExactly("ThingListThingAddedRequest.thingId: an id must reference ImmutableIdentifier");
	}

	@Test
	void idParameterMustReferenceImmutableIdentifier() {
		var api = fixture();
		api.getPaths().get(PAGE).getGet().getParameters().get(0).setSchema(new Schema<>().types(Set.of("string")));

		assertThat(violations(api))
			.containsExactly("GET " + PAGE + "?ownerId: an id must reference ImmutableIdentifier");
	}

	@Test
	void immutableIdentifierIsAPlainString() {
		var api = fixture();
		api.getComponents().getSchemas().get("ImmutableIdentifier").setReadOnly(true);

		assertThat(violations(api)).containsExactly("ImmutableIdentifier: must be a string without readOnly or format");
	}

	@Test
	void actionResponseNeedsStatusAndRefresh() {
		var api = fixture();
		api.getComponents().getSchemas().get("ThingListThingAddedResponse").setRequired(List.of("status"));

		assertThat(violations(api))
			.containsExactly("ThingListThingAddedResponse: an action response requires status and refresh");
	}

	@Test
	void errorResponsesAreProblemJson() {
		var api = fixture();
		var content = api.getComponents().getResponses().get("BadRequest").getContent();
		content.addMediaType("application/json", content.remove("application/problem+json"));

		assertThat(violations(api)).containsExactly("GET " + PAGE + " 400: errors are application/problem+json",
				"POST " + ACTION + " 400: errors are application/problem+json");
	}

	@Test
	void aPageIsNotPosted() {
		var api = fixture();
		var item = api.getPaths().get(PAGE);
		item.setPost(item.getGet());
		item.setGet(null);

		assertThat(violations(api)).containsExactly("POST " + PAGE + ": a page or fragment is loaded with GET");
	}

	@Test
	void anActionIsNotFetched() {
		var api = fixture();
		var item = api.getPaths().get(ACTION);
		item.setGet(item.getPost());
		item.setPost(null);

		assertThat(violations(api)).containsExactly("GET " + ACTION + ": an action is reported with POST");
	}

	@Test
	void pathAndComponentParametersAreCheckedToo() {
		var api = fixture();
		api.getPaths().get(PAGE).addParametersItem(plainParameter("pathLevelId"));
		api.getComponents().addParameters("Owner", plainParameter("ownerId"));

		assertThat(violations(api)).containsExactly(PAGE + "?pathLevelId: an id must reference ImmutableIdentifier",
				"parameters.Owner?ownerId: an id must reference ImmutableIdentifier");
	}

	@Test
	void idsInsideCompositionsAndMapsAreChecked() {
		var api = fixture();
		var request = api.getComponents().getSchemas().get("ThingListThingAddedRequest");
		request.addProperty("choice",
				new Schema<>().oneOf(List.of(objectWithPlain("oneOfId"))).anyOf(List.of(objectWithPlain("anyOfId"))));
		request.addProperty("byName", new Schema<>().additionalProperties(objectWithPlain("mapId")));

		assertThat(violations(api)).containsExactly(
				"ThingListThingAddedRequest.choice.oneOfId: an id must reference ImmutableIdentifier",
				"ThingListThingAddedRequest.choice.anyOfId: an id must reference ImmutableIdentifier",
				"ThingListThingAddedRequest.byName.mapId: an id must reference ImmutableIdentifier");
	}

	@Test
	void idempotencyKeyBelongsOnlyOnAnAction() {
		var api = fixture();
		api.getPaths()
			.get(PAGE)
			.getGet()
			.addParametersItem(new Parameter().$ref("#/components/parameters/IdempotencyKey"));

		assertThat(violations(api)).containsExactly("GET " + PAGE + ": Idempotency-Key belongs only on an action");
	}

	@Test
	void idempotencyKeyIsRequired() {
		var api = fixture();
		api.getComponents().getParameters().get("IdempotencyKey").setRequired(false);

		assertThat(violations(api)).containsExactly("POST " + ACTION + ": Idempotency-Key must be required");
	}

	@Test
	void idempotencyKeyIsAUuid() {
		var api = fixture();
		api.getComponents().getParameters().get("IdempotencyKey").getSchema().setFormat(null);

		assertThat(violations(api)).containsExactly("POST " + ACTION + ": Idempotency-Key must be a uuid");
	}

	private static Parameter plainParameter(String name) {
		return new Parameter().name(name).in("query").schema(new Schema<>().types(Set.of("string")));
	}

	@SuppressWarnings("rawtypes")
	private static Schema objectWithPlain(String property) {
		return new Schema<>().addProperty(property, new Schema<>().types(Set.of("string")));
	}

	@Test
	void everyConvertedContractFollowsTheConventions() throws IOException {
		try (var files = Files.newDirectoryStream(CONTRACTS, "*-v*.yaml")) {
			for (var file : files) {
				assertThat(violations(read(file))).as(file.toString()).isEmpty();
			}
		}
	}

	private static OpenAPI fixture() {
		return read(Path.of("src/test/resources/contract-conventions/valid.yaml"));
	}

	private static OpenAPI read(Path file) {
		// as written: resolving would replace the $refs the rules look for
		var api = new OpenAPIV3Parser().readLocation(file.toUri().toString(), null, new ParseOptions()).getOpenAPI();
		assertThat(api).as("%s is readable", file).isNotNull();
		return api;
	}

	private static final String IDENTIFIER = "#/components/schemas/ImmutableIdentifier";

	private static final String SCHEMA = "#/components/schemas/";

	/** category, page, then the fragment or the action. */
	private static final Pattern PAGE_PATH = Pattern
		.compile("/api/[^/]+/v\\d+/pages/([^/]+)(?:/fragments/([^/]+)|/actions/([^/]+))?");

	static List<String> violations(OpenAPI api) {
		var violations = new ArrayList<String>();
		api.getPaths().forEach((path, item) -> {
			var matcher = PAGE_PATH.matcher(path);
			if (matcher.matches()) {
				parameters(path, item.getParameters(), violations);
				item.readOperationsMap().forEach((method, operation) -> {
					var where = method + " " + path;
					var isAction = matcher.group(3) != null;
					if (isAction && method != HttpMethod.POST) {
						violations.add(where + ": an action is reported with POST");
					}
					if (!isAction && method != HttpMethod.GET) {
						violations.add(where + ": a page or fragment is loaded with GET");
					}
					idempotencyKey(api, where, isAction, item.getParameters(), violations);
					idempotencyKey(api, where, isAction, operation.getParameters(), violations);
					operation(api, where, matcher, operation, violations);
				});
			}
		});
		if (api.getComponents().getParameters() != null) {
			api.getComponents()
				.getParameters()
				.forEach((name, parameter) -> parameters("parameters." + name, List.of(parameter), violations));
		}
		var schemas = api.getComponents().getSchemas();
		schemas.forEach((name, schema) -> ids(name, schema, violations));
		var identifier = schemas.get("ImmutableIdentifier");
		if (identifier != null
				&& (!isString(identifier) || identifier.getReadOnly() != null || identifier.getFormat() != null)) {
			violations.add("ImmutableIdentifier: must be a string without readOnly or format");
		}
		return violations;
	}

	private static void operation(OpenAPI api, String where, MatchResult path, Operation operation,
			List<String> violations) {
		var page = pascal(path.group(1));
		var fragment = path.group(2);
		var action = path.group(3);
		var name = page + (fragment != null ? pascal(fragment) + "Fragment" : action != null ? pascal(action) : "Page");
		var operationId = Character.toLowerCase(name.charAt(0)) + name.substring(1);
		if (!operationId.equals(operation.getOperationId())) {
			violations.add(where + ": operationId must be " + operationId);
		}
		if (action != null && operation.getRequestBody() != null) {
			named(where, "request", operation.getRequestBody().getContent(), name + "Request", violations);
		}
		parameters(where, operation.getParameters(), violations);
		operation.getResponses().forEach((status, response) -> {
			var resolved = response.get$ref() == null ? response
					: api.getComponents().getResponses().get(last(response.get$ref()));
			if (status.startsWith("2")) {
				named(where, "response", resolved.getContent(), name + "Response", violations);
				if (action != null) {
					actionResponse(api, name + "Response", violations);
				}
			}
			else if ((status.startsWith("4") || status.startsWith("5")) && (resolved.getContent() == null
					|| !resolved.getContent().containsKey("application/problem+json"))) {
				violations.add(where + " " + status + ": errors are application/problem+json");
			}
		});
	}

	private static void parameters(String where, List<Parameter> parameters, List<String> violations) {
		if (parameters == null) {
			return;
		}
		for (var parameter : parameters) {
			if (parameter.getName() != null && parameter.getName().endsWith("Id")
					&& !isIdentifier(parameter.getSchema())) {
				violations.add(where + "?" + parameter.getName() + ": an id must reference ImmutableIdentifier");
			}
		}
	}

	/** ARCHITECTURE-014: declared only by an action that needs it, required, a UUID. */
	private static void idempotencyKey(OpenAPI api, String where, boolean isAction, List<Parameter> parameters,
			List<String> violations) {
		if (parameters == null) {
			return;
		}
		for (var parameter : parameters) {
			var resolved = (parameter.get$ref() != null)
					? api.getComponents().getParameters().get(last(parameter.get$ref())) : parameter;
			if (!"Idempotency-Key".equalsIgnoreCase(resolved.getName())) {
				continue;
			}
			if (!isAction) {
				violations.add(where + ": Idempotency-Key belongs only on an action");
			}
			if (!Boolean.TRUE.equals(resolved.getRequired())) {
				violations.add(where + ": Idempotency-Key must be required");
			}
			if (!"uuid".equals(resolved.getSchema().getFormat())) {
				violations.add(where + ": Idempotency-Key must be a uuid");
			}
		}
	}

	private static void named(String where, String what, Content content, String expected, List<String> violations) {
		var media = content == null ? null : content.get("application/json");
		var schema = media == null ? null : media.getSchema();
		if (schema == null || !(SCHEMA + expected).equals(schema.get$ref())) {
			violations.add(where + ": " + what + " schema must be " + expected);
		}
	}

	private static void actionResponse(OpenAPI api, String name, List<String> violations) {
		var schema = api.getComponents().getSchemas().get(name);
		if (schema != null
				&& (schema.getRequired() == null || !schema.getRequired().containsAll(List.of("status", "refresh")))) {
			violations.add(name + ": an action response requires status and refresh");
		}
	}

	/**
	 * Every property whose name ends in Id, however deep. A $ref is checked where it is
	 * declared.
	 */
	private static void ids(String where, Schema<?> schema, List<String> violations) {
		if (schema.getItems() != null) {
			ids(where, schema.getItems(), violations);
		}
		if (schema.getProperties() != null) {
			schema.getProperties().forEach((property, value) -> {
				if (property.endsWith("Id") && !isIdentifier(value)) {
					violations.add(where + "." + property + ": an id must reference ImmutableIdentifier");
				}
				ids(where + "." + property, value, violations);
			});
		}
		for (var parts : Arrays.asList(schema.getAllOf(), schema.getOneOf(), schema.getAnyOf())) {
			if (parts != null) {
				parts.forEach(part -> ids(where, (Schema<?>) part, violations));
			}
		}
		if (schema.getAdditionalProperties() instanceof Schema<?> values) {
			ids(where, values, violations);
		}
	}

	private static boolean isIdentifier(Schema<?> schema) {
		return schema != null && IDENTIFIER.equals(schema.get$ref());
	}

	private static boolean isString(Schema<?> schema) {
		return "string".equals(schema.getType()) || Set.of("string").equals(schema.getTypes());
	}

	private static String last(String ref) {
		return ref.substring(ref.lastIndexOf('/') + 1);
	}

	/** thing-list and thingAdded become ThingList and ThingAdded. */
	private static String pascal(String segment) {
		return Arrays.stream(segment.split("-"))
			.map(part -> Character.toUpperCase(part.charAt(0)) + part.substring(1))
			.collect(Collectors.joining());
	}

}
