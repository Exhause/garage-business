package ru.rsatu.services;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.rsatu.dto.OwnedCarDto;
import ru.rsatu.dto.ClientWithCarsDto;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RentalUnitTest {
    @ParameterizedTest
    @CsvSource({"100.05,1.1,110.06", "100.15,1.1,110.16", "20,0.75,15.00", "12.34,1,12.34"})
    void scalesPrice(String price, String factor, String expected) {
        assertEquals(new BigDecimal(expected),
            BoxStorageCarService.scaledPrice(new BigDecimal(price), new BigDecimal(factor)));
    }

    @ParameterizedTest
    @CsvSource({",false", "7,true"})
    void occupancy(Long box, boolean expected) {
        assertEquals(expected, new OwnedCarDto(3L, "Ford", box).occupyingBox);
    }

    @ParameterizedTest
    @CsvSource({",Ivanov Ivan", "Petrovich,Ivanov Ivan Petrovich"})
    void clientName(String middle, String expected) {
        assertEquals(expected, new ClientWithCarsDto(1L, "Ivanov", "Ivan", middle, null).fullName);
    }
}
