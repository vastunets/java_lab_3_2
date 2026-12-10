package org.sky.service.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.sky.service.exception.InvalidSubscriptionException;

@Getter
@ToString(callSuper = true)
@SuperBuilder
public class CorporateSubscription extends SoftwareLicense {

    @Builder.Default
    private final int activeLicensesCount = 1;

    public CorporateSubscription(String productName, double basePrice, String tier, int activeLicensesCount) {
        super(productName, basePrice, tier);
        if (activeLicensesCount < 1) {
            throw new InvalidSubscriptionException(
                    "Количество лицензий в CorporateSubscription должно быть >= 1: " + activeLicensesCount
            );
        }
        this.activeLicensesCount = activeLicensesCount;
    }

    @Override
    public double calculateBillingPrice() {
        double optionsTotal = getAppliedOptions().stream()
                .mapToDouble(CloudSync::getBasePrice)
                .sum();

        double total = (getBasePrice() * resolveTierMultiplier() + optionsTotal) * activeLicensesCount;
        return Math.round(total * 100.0) / 100.0;
    }
}