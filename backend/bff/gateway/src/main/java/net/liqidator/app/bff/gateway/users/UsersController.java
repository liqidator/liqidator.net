package net.liqidator.app.bff.gateway.users;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public HTTP contract of contracts/external/users-v1.yaml; the work is the core's.
 */
@RestController
@RequestMapping("/api/v1/users")
class UsersController {

	private final UsersClient users;

	UsersController(UsersClient users) {
		this.users = users;
	}

	record CreateUserBody(String registrationId, String email, String firstName, String lastName) {
	}

	record CreatedUser(String userId) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL) // the contract says absent, not null
	record UserView(String userId, String email, String firstName, String lastName) {
	}

	record UserList(List<UserView> users) {
	}

	@GetMapping
	UserList list() {
		return new UserList(users.list().stream().map(UsersController::view).toList());
	}

	@PostMapping
	ResponseEntity<CreatedUser> create(@RequestBody CreateUserBody body) {
		var registrationId = uuid(body.registrationId());
		var email = body.email();
		if (email == null || email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+")) {
			throw new BadRequestException("email is missing or not an address");
		}
		var first = name(body.firstName());
		var last = name(body.lastName());
		var id = users.create(registrationId, email, first, last);
		return ResponseEntity.created(URI.create("/api/v1/users/" + id)).body(new CreatedUser(id.toString()));
	}

	@GetMapping("/{userId}")
	UserView get(@PathVariable("userId") String userId) {
		return view(users.get(uuid(userId)));
	}

	@DeleteMapping("/{userId}")
	ResponseEntity<Void> delete(@PathVariable("userId") String userId) {
		users.delete(uuid(userId));
		return ResponseEntity.noContent().build();
	}

	private static UserView view(GetUserResponse user) {
		return new UserView(user.getUserId(), user.getEmail(), blankToNull(user.getFirstName()),
				blankToNull(user.getLastName()));
	}

	private static UUID uuid(String value) {
		try {
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new BadRequestException("not a UUID");
		}
	}

	private static String name(String value) {
		if (value != null && value.length() > 100) {
			throw new BadRequestException("a name is longer than 100 characters");
		}
		return value == null ? "" : value;
	}

	private static String blankToNull(String value) {
		return value.isEmpty() ? null : value;
	}

}
