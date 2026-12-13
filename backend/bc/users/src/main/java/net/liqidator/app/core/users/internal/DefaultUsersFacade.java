package net.liqidator.app.core.users.internal;
import net.liqidator.app.core.users.UsersFacade;
import org.springframework.stereotype.Service;
@Service class DefaultUsersFacade implements UsersFacade { public String name() { return "users"; } }
