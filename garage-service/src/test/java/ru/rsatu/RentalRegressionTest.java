package ru.rsatu;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;
import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.get;
import static org.hamcrest.Matchers.*;


import java.util.LongSummaryStatistics;
import org.junit.jupiter.api.Tag;

@QuarkusTest
@Tag("regression")
class RentalRegressionTest {
    private static final String FILTER = "/clients/with-cars/rent-ends-by-date?date=";
    private static final String RENT = "/box-storage-car";

    @Test
    void rentalCycle() {
        given().contentType("application/json").post("/boxes").then().statusCode(204);
        int id = get("/boxes").then().statusCode(200).extract().jsonPath().getInt("[0].id");
        given().contentType("application/json").body("{\"name\":\"Volvo\"}")
            .post("/brands").then().statusCode(204);
        int brand = get("/brands").then().statusCode(200).extract().jsonPath().getInt("[0].id");
        given().contentType("application/json").body("{\"firstName\":\"Ivan\",\"lastName\":\"Ivanov\"}")
            .post("/clients").then().statusCode(204);
        int client = get("/clients/with-cars").then().statusCode(200).extract().jsonPath().getInt("[0].id");
        given().contentType("application/json").body(java.util.Map.of("brandId", brand, "clientId", client))
            .post("/cars").then().statusCode(204);
        int carId = get("/clients/with-cars").then().statusCode(200).extract().jsonPath()
            .getInt("[0].ownedCars[0].carId");
        String details = "/boxes/" + id;
        String compatible = "/boxes/specialized-on-car/" + carId;

        get(details).then().statusCode(200).body("free", is(true), "allowedBrands", empty());
        get(compatible).then().statusCode(200).body("$", empty());
        String spec = "/box-specialization-brand/" + id;
        given().contentType("application/json").queryParam("brandId", brand).post(spec).then().statusCode(204);
        get(compatible).then().statusCode(200).body("$", hasItem(id));
        given().contentType("application/json").body("""
            {"boxId":%d,"carId":%d,"receiptNumber":"R12","startDate":"2027-01-01",
             "endDate":"2027-01-10","pricePerDay":100.05}
            """.formatted(id, carId)).post(RENT).then().statusCode(204);
        get(details).then().statusCode(200).body("free", is(false),
            "rentInfo.receiptNumber", is("R12"), "rentInfo.brandName", is("Volvo"),
            "rentInfo.clientFullName", is("Ivanov Ivan"), "rentInfo.pricePerDay", is(100.05f));
        get(compatible).then().statusCode(200).body("$", empty());
        get("/boxes/free").then().statusCode(200).body("$", not(hasItem(id)));
        get("/clients/with-cars").then().statusCode(200).body("[0].ownedCars[0].occupyingBox", is(true));
        get(FILTER + "2027-01-09").then().statusCode(200).body("$", empty());
        get(FILTER + "2027-01-10").then().statusCode(200).body("[0].ownedCars[0].boxId", is(id));
        given().put(RENT + "/prices-multiplier?factor=1.1").then().statusCode(204);
        get(details).then().body("rentInfo.pricePerDay", is(110.06f));
        for (String path : new String[]{"/boxes/free", "/clients/with-cars", FILTER + "2027-01-10"}) {
            LongSummaryStatistics times = new LongSummaryStatistics();
            for (int i = 0; i < 10; i++) {
                times.accept(get(path).then().statusCode(200).extract().time());
            }
            System.out.printf("%s mean=%.2f ms max=%d ms%n", path, times.getAverage(), times.getMax());
        }
        given().delete(RENT + "/" + id + "/" + carId).then().statusCode(204);
        get("/boxes/free").then().statusCode(200).body("$", hasItem(id));
        get(details).then().body("free", is(true), "rentInfo", nullValue());
        given().delete(spec + "/" + brand).then().statusCode(204);
        get(details).then().body("allowedBrands", empty());
        given().delete(details).then().statusCode(204);
        get("/boxes/free").then().body("$", not(hasItem(id)));
        given().delete("/cars/" + carId).then().statusCode(204);
        get("/clients/with-cars").then().body("[0].ownedCars", empty());
        given().delete("/clients/" + client).then().statusCode(204);
        get("/clients/with-cars").then().body("$", empty());
        given().delete("/brands/" + brand).then().statusCode(204);
        get("/brands").then().body("$", empty());
    }
}
