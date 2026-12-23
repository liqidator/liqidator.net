package net.liqidator.app.shared.outbox.autoconfigure;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import io.namastack.outbox.annotation.OutboxHandler;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

/** Finds the message handlers of the application. */
final class OutboxHandlers {

	private OutboxHandlers() {
	}

	static Map<Method, OutboxHandler> annotated(ListableBeanFactory beans) {
		var handlers = new HashMap<Method, OutboxHandler>();
		for (var name : beans.getBeanDefinitionNames()) {
			var type = beans.getType(name, false);
			if (type != null) {
				handlers.putAll(MethodIntrospector.selectMethods(ClassUtils.getUserClass(type),
						(MethodIntrospector.MetadataLookup<OutboxHandler>) method -> AnnotatedElementUtils
							.findMergedAnnotation(method, OutboxHandler.class)));
			}
		}
		return handlers;
	}

}
