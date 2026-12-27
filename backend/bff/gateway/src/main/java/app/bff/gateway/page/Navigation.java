package app.bff.gateway.page;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;
import java.util.UUID;

/**
 * Where the client goes after an action: a logical page, never a route of the frontend.
 *
 * @param page the page name as in its URL
 * @param params the page's context, left out when it has none
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Navigation(String page, Map<String, String> params) {

	public static Navigation toUserManagement() {
		return new Navigation("user-management", null);
	}

	public static Navigation toUserDetail(UUID userId) {
		return new Navigation("user-detail", Map.of("userId", userId.toString()));
	}

}
