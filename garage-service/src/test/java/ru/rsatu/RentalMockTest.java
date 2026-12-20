package ru.rsatu;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;
import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.get;
import static org.hamcrest.Matchers.*;
import io.quarkus.test.InjectMock;
import ru.rsatu.services.BoxStorageCarService;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;

@QuarkusTest
class RentalMockTest {
    @InjectMock BoxStorageCarService service;

    @Test
    void forwardsFactor() {
        given().put("/box-storage-car/prices-multiplier?factor=0.85").then().statusCode(204);
        verify(service).multiplyPrices(new BigDecimal("0.85"));
    }

    @Test
    void rejectsMalformedBody() {
        given().contentType("application/json").body("{\"carId\":\"abc\"}")
            .post("/box-storage-car").then().statusCode(400);
        verifyNoInteractions(service);
    }

    @Test
    void forwardsIdsInOrder() {
        given().delete("/box-storage-car/17/42").then().statusCode(204);
        verify(service).deleteBoxStorageCar(17L, 42L);
    }
}
