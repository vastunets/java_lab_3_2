package org.sky.service.billing;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.datafaker.Faker;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidEmailException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.CloudSync;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.PromoCode;
import org.sky.service.model.SoftwareLicense;
import org.sky.service.model.UserSubscription;
import org.sky.service.service.NotificationService;

@Slf4j
@RequiredArgsConstructor
public class LicenseServer {
    private static final String EMAIL_REGEX = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";

    private static int totalSubscribersCount = 0;
    private static double totalRevenue = 0.0;

    @NonNull
    private final NotificationService notificationService;
    private final Map<String, SoftwareLicense> database = new HashMap<>();
    private final Map<String, Double> balances = new HashMap<>();

    public void registerSubscription(String email, SoftwareLicense sub, double initialBalance)
            throws DuplicateSubscriptionException {
        if (email == null || !email.matches(EMAIL_REGEX)) {
            throw new InvalidEmailException("Некорректный email при регистрации: " + email);
        }
        if (sub == null) {
            throw new IllegalArgumentException("Подписка не может быть null.");
        }
        if (initialBalance < 0) {
            throw new IllegalArgumentException("Начальный баланс не может быть отрицательным: " + initialBalance);
        }
        if (database.containsKey(email)) {
            throw new DuplicateSubscriptionException("Подписка с email '" + email + "' уже зарегистрирована.");
        }

        database.put(email, sub);
        balances.put(email, initialBalance);
    }

    public void processPaymentByEmail(String email)
            throws SubscriptionNotFoundException, InsufficientFundsException, PromoCodeExpiredException {
        SoftwareLicense sub = database.get(email);
        if (sub == null) {
            throw new SubscriptionNotFoundException("Пользователь с email " + email + " не зарегистрирован в системе!");
        }

        try {
            if (sub.getAppliedPromo() != null && sub.getAppliedPromo().isExpired()) {
                throw new PromoCodeExpiredException(
                        "Срок действия промокода '" + sub.getAppliedPromo().getCode() + "' истёк!"
                );
            }

            double finalPrice = sub.calculateBillingPrice();
            double currentBalance = balances.getOrDefault(email, 0.0);

            if (currentBalance < finalPrice) {
                throw new InsufficientFundsException(
                        String.format("Недостаточно средств для %s: баланс %.2f, требуется %.2f",
                                email, currentBalance, finalPrice)
                );
            }

            balances.put(email, Math.round((currentBalance - finalPrice) * 100.0) / 100.0);
            totalSubscribersCount++;
            totalRevenue = Math.round((totalRevenue + finalPrice) * 100.0) / 100.0;

            String message = String.format(
                    "Оплачена подписка '%s' (тариф: %s). Списано: %.2f",
                    sub.getProductName(),
                    sub.getTier(),
                    finalPrice
            );
            notificationService.sendNotification(message, email);
        } finally {
            log.info("Завершена попытка проведения платежа для: {}", email);
        }
    }

    public void generateUsers(int count) {
        Faker faker = new Faker();
        Random random = new Random();
        String[] tiers = {"Individual", "Business", "Enterprise"};
        String[] optionNames = {"Git Cloud Sync", "Auto Backup", "Team Workspace", "4K Streaming", "Priority Support"};

        int created = 0;
        while (created < count) {
            String email = faker.internet().emailAddress();
            if (!email.matches(EMAIL_REGEX) || database.containsKey(email)) {
                continue;
            }

            String ownerAndProduct = faker.name().fullName() + " — " + faker.app().name();
            double basePrice = 200 + random.nextInt(1800);
            String tier = tiers[random.nextInt(tiers.length)];
            double balance = 1000 + random.nextInt(30000);

            SoftwareLicense sub;
            if (random.nextBoolean()) {
                sub = UserSubscription.builder()
                        .productName(ownerAndProduct)
                        .basePrice(basePrice)
                        .tier(tier)
                        .build();
            } else {
                sub = CorporateSubscription.builder()
                        .productName(ownerAndProduct)
                        .basePrice(basePrice)
                        .tier(tier)
                        .activeLicensesCount(2 + random.nextInt(5))
                        .build();
            }

            int optionsCount = 1 + random.nextInt(3);
            for (int j = 0; j < optionsCount; j++) {
                sub.addOption(CloudSync.builder()
                        .title(optionNames[random.nextInt(optionNames.length)])
                        .basePrice(50 + random.nextInt(350))
                        .build());
            }

            if (sub instanceof UserSubscription && random.nextBoolean()) {
                PromoCode promo = PromoCode.builder()
                        .code("PROMO" + (100 + random.nextInt(900)))
                        .discountPercent(5 + random.nextInt(26))
                        .expirationDate(LocalDate.now().plusDays(10 + random.nextInt(90)))
                        .build();
                try {
                    sub.applyPromo(promo);
                } catch (PromoCodeExpiredException e) {
                    log.warn("Пропущен просроченный промокод: {}", e.getMessage());
                }
            }

            try {
                registerSubscription(email, sub, balance);
                created++;
            } catch (DuplicateSubscriptionException ignored) {
                // Дубликаты уже отфильтрованы проверкой containsKey выше
            }
        }
    }

    // Stream API: фильтрация и поиск VIP-клиентов дороже minPrice
    public List<SoftwareLicense> findVipClients(double minPrice) {
        return database.values().stream()
                .filter(sub -> sub.calculateBillingPrice() > minPrice)
                .toList();
    }

    // Stream API: агрегация общей расчётной выручки по всей базе
    public double calculateTotalRevenue() {
        double sum = database.values().stream()
                .mapToDouble(SoftwareLicense::calculateBillingPrice)
                .sum();
        return Math.round(sum * 100.0) / 100.0;
    }

    // Stream API: подсчёт количества подписок определённого тарифа
    public long countByTier(String tier) {
        return database.values().stream()
                .filter(sub -> sub.getTier().equalsIgnoreCase(tier))
                .count();
    }

    // Stream API: группировка подписок по тарифам
    public Map<String, List<SoftwareLicense>> groupByTier() {
        return database.values().stream()
                .collect(Collectors.groupingBy(SoftwareLicense::getTier));
    }

    public int getDatabaseSize() {
        return database.size();
    }

    public static int getTotalSubscribersCount() {
        return totalSubscribersCount;
    }

    public static double getTotalRevenue() {
        return totalRevenue;
    }

    public static void printGlobalStats() {
        log.info("Глобальная статистика LicenseServer: оплачено подписок = {}, выручка = {}",
                totalSubscribersCount, String.format("%.2f", totalRevenue));
    }
}
