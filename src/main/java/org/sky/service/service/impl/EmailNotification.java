package org.sky.service.service.impl;

import org.sky.service.exception.InvalidEmailException;
import org.sky.service.service.NotificationService;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class EmailNotification implements NotificationService {
    private static final String EMAIL_REGEX = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";

    @Override
    public void sendNotification(String message, String recipient) {
        if (recipient == null || !recipient.matches(EMAIL_REGEX)) {
            throw new InvalidEmailException("Некорректный email получателя: " + recipient);
        }
        log.info("[EMAIL] На адрес {} отправлено письмо: {}", recipient, message);
    }
}
