package net.liqidator.app.core.notifications.application;

import net.liqidator.app.core.notifications.api.NotificationsFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultNotificationsFacade implements NotificationsFacade {

	public String name() {
		return "notifications";
	}

}
