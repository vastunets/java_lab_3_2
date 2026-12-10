package org.sky.service.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@Builder
public class CloudSync {
    private final String title;
    private double basePrice;

    public CloudSync(String title, double basePrice) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Название опции не может быть пустым.");
        }
        if (basePrice < 0) {
            throw new IllegalArgumentException("Стоимость не может быть отрицательной: " + basePrice);
        }
        this.title = title;
        this.basePrice = basePrice;
    }
}
