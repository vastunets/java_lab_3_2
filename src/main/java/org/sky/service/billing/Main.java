package org.sky.service.billing;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidEmailException;
import org.sky.service.exception.InvalidPromoCodeException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.CloudSync;
import org.sky.service.model.PromoCode;
import org.sky.service.model.SoftwareLicense;
import org.sky.service.model.UserSubscription;
import org.sky.service.service.impl.EmailNotification;

@Slf4j
public class Main {
    public static void main(String[] args) {
        LicenseServer server = new LicenseServer(new EmailNotification());

        // Этап 3: Генерация 50 пользователей через Datafaker
        log.info("=== Генерация 50 пользователей через Datafaker ===");
        server.generateUsers(50);
        log.info("Всего зарегистрировано подписок в базе: {}", server.getDatabaseSize());

        // Этап 4: Аналитика через Stream API
        log.info("=== Аналитика Stream API ===");
        double totalDatabaseRevenue = server.calculateTotalRevenue();
        log.info("Общая расчётная выручка по базе: {}", String.format("%.2f", totalDatabaseRevenue));

        double vipThreshold = 5000.0;
        List<SoftwareLicense> vipClients = server.findVipClients(vipThreshold);
        log.info("VIP-клиентов с чеком > {}: {}", vipThreshold, vipClients.size());
        vipClients.stream()
                .limit(5)
                .forEach(sub -> log.info("  VIP: '{}' (тариф: {}, итого: {})",
                        sub.getProductName(), sub.getTier(), String.format("%.2f", sub.calculateBillingPrice())));

        log.info("Подписок на тарифе Enterprise: {}", server.countByTier("Enterprise"));

        Map<String, List<SoftwareLicense>> groupedByTier = server.groupByTier();
        groupedByTier.forEach((tier, list) ->
                log.info("  Тариф '{}': {} подписок", tier, list.size()));

        // Демонстрация обработки исключений и работы с PromoCode / Builder
        log.info("=== Проверка сценариев обработки исключений ===");

        try {
            server.processPaymentByEmail("fake@mail.com");
        } catch (SubscriptionNotFoundException e) {
            log.info("[CHECKED: SubscriptionNotFoundException] {}", e.getMessage());
        } catch (InsufficientFundsException | PromoCodeExpiredException e) {
            log.error("[ОШИБКА ОПЛАТЫ] {}", e.getMessage());
        }

        try {
            new UserSubscription("BrokenApp", -100.0, "Individual");
        } catch (InvalidSubscriptionException e) {
            log.info("[UNCHECKED: InvalidSubscriptionException] {}", e.getMessage());
        }

        try {
            PromoCode expiredPromo = PromoCode.builder()
                    .code("OLD2020")
                    .discountPercent(20)
                    .expirationDate(LocalDate.now().minusDays(1))
                    .build();
            UserSubscription sub = UserSubscription.builder()
                    .productName("Editor Pro")
                    .basePrice(400.0)
                    .tier("Business")
                    .build();
            sub.addOption(new CloudSync("Auto Backup", 150.0));
            sub.applyPromo(expiredPromo);
        } catch (PromoCodeExpiredException e) {
            log.info("[CHECKED: PromoCodeExpiredException] {}", e.getMessage());
        }

        try {
            PromoCode.builder()
                    .code("bad promo")
                    .discountPercent(150)
                    .expirationDate(LocalDate.now().plusDays(10))
                    .build();
        } catch (InvalidPromoCodeException e) {
            log.info("[UNCHECKED: InvalidPromoCodeException] {}", e.getMessage());
        }

        try {
            UserSubscription poorSub = new UserSubscription("ProTool", 2000.0, "Enterprise");
            server.registerSubscription("poor@example.com", poorSub, 100.0);
            server.processPaymentByEmail("poor@example.com");
        } catch (InsufficientFundsException e) {
            log.info("[CHECKED: InsufficientFundsException] {}", e.getMessage());
        } catch (DuplicateSubscriptionException | SubscriptionNotFoundException | PromoCodeExpiredException e) {
            log.error("[ОШИБКА] {}", e.getMessage());
        }

        try {
            server.registerSubscription("wrong-email", new UserSubscription("App", 300.0), 500.0);
        } catch (InvalidEmailException e) {
            log.info("[UNCHECKED: InvalidEmailException] {}", e.getMessage());
        } catch (DuplicateSubscriptionException e) {
            log.error("[ДУБЛИКАТ] {}", e.getMessage());
        }

        log.info("=== Программа успешно завершила работу ===");
    }
}
