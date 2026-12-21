package service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConsoleNotificationService implements NotificationService {
    private static final Logger logger = LoggerFactory.getLogger(ConsoleNotificationService.class);

    @Override
    public void sendNotification(String message) {
        logger.info("Notification sent: {}", message);
    }
}
