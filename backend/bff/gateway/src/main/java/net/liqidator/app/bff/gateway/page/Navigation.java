package net.liqidator.app.bff.gateway.page;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/**
 * Where the client goes after an action: a logical page, never a route of the frontend.
 *
 * @param page the page name as in its URL
 * @param params the page's context, left out when it has none
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Navigation(String page, Map<String, String> params) {

}
