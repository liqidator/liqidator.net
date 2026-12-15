package net.liqidator.app.core.notifications.internal;

import net.liqidator.app.core.notifications.NotificationsFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultNotificationsFacade implements NotificationsFacade {

	public String name() {
		return "notifications";
	}

}
