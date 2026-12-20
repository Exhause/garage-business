package ru.rsatu;

import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ru.rsatu.dto.BoxStorageCarSaveDto;
import ru.rsatu.entities.*;
import ru.rsatu.services.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
@Tag("regression")
class RentalRulesTest {
    @Inject BoxService boxes;
    @Inject BoxStorageCarService rentals;
    @Inject BoxSpecializationBrandService specializations;

    private BoxStorageCarSaveDto prepare(boolean compatible) {
        Box box = new Box();
        box.persist();
        Brand brand = new Brand();
        brand.name = "Ford";
        brand.persist();
        Client owner = new Client();
        owner.firstName = "Anna";
        owner.lastName = "Orlova";
        owner.persist();
        Car car = new Car();
        car.brand = brand;
        car.client = owner;
        car.persist();
        if (compatible) specializations.addSpecialization(box.id, brand.id);
        BoxStorageCarSaveDto dto = new BoxStorageCarSaveDto();
        dto.carId = car.id;
        dto.boxId = box.id;
        dto.receiptNumber = "R13";
        dto.startDate = LocalDate.of(2027, 1, 1);
        dto.endDate = dto.startDate.plusDays(2);
        dto.pricePerDay = BigDecimal.TEN;
        return dto;
    }

    @Test
    @TestTransaction
    void incompatibleBrand() {
        var dto = prepare(false);
        var error = assertThrows(IllegalArgumentException.class, () -> rentals.createBoxStorageCar(dto));
        assertEquals("Box does not support this car brand", error.getMessage());
    }

    @Test
    @TestTransaction
    void occupiedBox() {
        var dto = prepare(true);
        rentals.createBoxStorageCar(dto);
        assertThrows(IllegalStateException.class, () -> boxes.deleteBox(dto.boxId));
    }
}
