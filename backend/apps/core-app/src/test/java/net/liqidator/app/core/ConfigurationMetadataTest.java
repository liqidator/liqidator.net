package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** TECHNOLOGY-021 Section 13: every own property is documented in the metadata. */
class ConfigurationMetadataTest {

	@Test
	void everyOwnPropertyHasADescription() throws IOException {
		var mapper = JsonMapper.builder().build();
		var own = new ArrayList<JsonNode>();
		for (var url : Collections
			.list(getClass().getClassLoader().getResources("META-INF/spring-configuration-metadata.json"))) {
			try (var in = url.openStream()) {
				mapper.readTree(in).path("properties").forEach(property -> {
					if (property.path("name").asString().startsWith("liqidator.")) {
						own.add(property);
					}
				});
			}
		}
		assertThat(own).as("own properties in the metadata").isNotEmpty();
		assertThat(own).allSatisfy(
				property -> assertThat(property.path("description").asString()).as(property.path("name").asString())
					.isNotBlank());
	}

}
