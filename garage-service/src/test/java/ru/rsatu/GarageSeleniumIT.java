package ru.rsatu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.openqa.selenium.support.ui.ExpectedConditions.*;

// Запуск из garage-service при работающем приложении: mvn test -Dtest=GarageSeleniumIT
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GarageSeleniumIT {
    private final String baseUrl = System.getProperty("garage.url", "http://localhost")
            .replaceFirst("/+$", "");
    private final ObjectMapper mapper = new ObjectMapper();
    private WebDriver driver;
    private WebDriverWait wait;

    private static final By DIALOG = By.cssSelector("[role='dialog']");
    private static final By BOX = By.xpath("//p[starts-with(.,'Бокс ')]");
    private static final By PRICE = By.xpath("//p[contains(.,'₽/день')]");
    private static final By CAR = By.xpath("//p[starts-with(.,'Авто #')]");
    private static final By BRAND = By.xpath("//p[starts-with(.,'Марка ')]");

    @BeforeAll
    void startBrowser() {
        ChromeOptions options = new ChromeOptions().addArguments("--window-size=1440,1000");
        if (Boolean.getBoolean("garage.headless")) {
            options.addArguments("--headless=new");
        }
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    @AfterAll
    void closeBrowser() {
        if (driver != null) {
            driver.quit();
        }
    }

    private JsonNode api(String path) throws IOException {
        driver.get(baseUrl + "/api/" + path);
        WebElement json = wait.until(visibilityOfElementLocated(By.tagName("pre")));
        return mapper.readTree(json.getDomProperty("textContent"));
    }

    private JsonNode list(String path) throws IOException {
        JsonNode data = api(path);
        assertTrue(data.isArray(), "Ожидался JSON-массив для " + path);
        return data;
    }

    @Test
    @DisplayName("Навигация — пункты главного меню и их адреса")
    void navigation() {
        driver.get(baseUrl);
        Map.of("О программе", "/", "Управление Боксами", "/boxes",
                "Управление Ценами", "/prices", "Клиенты и Автомобили", "/clients-cars",
                "Обслуживаемые Марки", "/brands").forEach((title, path) -> {
            WebElement link = wait.until(elementToBeClickable(By.linkText(title)));
            assertEquals(baseUrl + path, link.getDomProperty("href"), title);
        });
    }

    private void checkBoxes(List<String> expected) {
        By rows = By.xpath("//p[starts-with(.,'Бокс ')]/..");
        wait.until(d -> d.findElements(rows).size() == expected.size());
        List<String> actual = driver.findElements(rows).stream()
                .map(row -> row.getText().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT))
                .sorted().toList();
        assertEquals(expected.stream().sorted().toList(), actual);
    }

    @Test
    @DisplayName("ПМИ 3.1.9 — фильтрация свободных боксов и возврат полного списка")
    void freeBoxesFilter() throws IOException {
        List<String> all = new ArrayList<>();
        List<String> free = new ArrayList<>();
        for (JsonNode box : list("boxes")) {
            boolean available = box.required("free").asBoolean();
            String row = "бокс " + box.required("id").asText() + (available ? " свободен" : " занят");
            all.add(row);
            if (available) {
                free.add(row);
            }
        }
        assertFalse(all.isEmpty(), "Для проверки фильтра нужен хотя бы один бокс");
        List<String> fromApi = new ArrayList<>();
        for (JsonNode id : list("boxes/free")) {
            assertTrue(id.isIntegralNumber());
            fromApi.add("бокс " + id.asText() + " свободен");
        }
        assertEquals(free.stream().sorted().toList(), fromApi.stream().sorted().toList());
        section("Управление Боксами");
        By filter = By.xpath("//label[normalize-space()='Показать только свободные']");
        checkBoxes(all);
        wait.until(elementToBeClickable(filter)).click();
        wait.until(d -> d.findElement(By.cssSelector("input[type=checkbox]")).isSelected());
        if (free.isEmpty()) {
            wait.until(visibilityOfElementLocated(By.xpath("//p[.='Боксы не найдены']")));
        }
        checkBoxes(free);
        wait.until(elementToBeClickable(filter)).click();
        wait.until(d -> !d.findElement(By.cssSelector("input[type=checkbox]")).isSelected());
        checkBoxes(all);
    }

    @Test
    @DisplayName("ПМИ 3.1.14 — сверка марок на странице со справочником через API")
    void brandsDirectory() throws IOException {
        JsonNode brands = list("brands");
        for (JsonNode brand : brands) {
            assertTrue(brand.path("id").isIntegralNumber());
            assertTrue(brand.path("name").isTextual());
        }
        List<String> expected = StreamSupport.stream(brands.spliterator(), false)
                .map(b -> "Марка " + b.required("name").asText()).sorted().toList();
        section("Обслуживаемые Марки");
        wait.until(visibilityOfElementLocated(By.xpath("//*[text()='Обслуживаемые Марки Автомобилей']")));
        By names = By.xpath("//p[starts-with(.,'Марка ')]");
        if (expected.isEmpty()) {
            wait.until(visibilityOfElementLocated(By.xpath("//p[.='Марки не найдены']")));
        } else {
            wait.until(visibilityOfElementLocated(names));
        }
        assertEquals(expected, driver.findElements(names).stream().map(WebElement::getText).sorted().toList());
    }

    @Test
    @DisplayName("ПМИ 3.2 — JSON списка боксов и карточки бокса")
    void boxesJson() throws IOException {
        JsonNode boxes = list("boxes");
        assertFalse(boxes.isEmpty(), "Для проверки карточки нужен бокс");
        for (JsonNode box : boxes) {
            assertTrue(box.path("id").isIntegralNumber());
            assertTrue(box.path("free").isBoolean());
        }
        JsonNode first = boxes.get(0);
        JsonNode detail = api("boxes/" + first.get("id").asText());
        assertEquals(first.get("free"), detail.get("free"));
        assertTrue(detail.has("rentInfo"));
        assertTrue(detail.path("allowedBrands").isArray());
    }

    @Test
    @DisplayName("ПМИ 3.2 — JSON клиентов и их автомобилей")
    void clientsWithCarsJson() throws IOException {
        int cars = 0;
        for (JsonNode client : list("clients/with-cars")) {
            assertTrue(client.path("id").isIntegralNumber());
            assertTrue(client.path("fullName").isTextual());
            if (client.has("address")) {
                assertTrue(client.get("address").isTextual(), "Поле address должно быть строкой");
            }
            assertTrue(client.path("ownedCars").isArray());
            for (JsonNode car : client.get("ownedCars")) {
                cars++;
                assertTrue(car.path("carId").isIntegralNumber());
                assertTrue(car.path("brandName").isTextual());
                assertTrue(car.path("occupyingBox").isBoolean());
                if (car.get("occupyingBox").asBoolean()) {
                    assertTrue(car.path("boxId").isIntegralNumber());
                } else {
                    assertFalse(car.hasNonNull("boxId"));
                }
            }
        }
        assertTrue(cars > 0, "Нужен клиент с автомобилем");
    }

    private WebElement visible(By by) {
        return wait.until(visibilityOfElementLocated(by));
    }

    private By button(String text) {
        return By.xpath(".//button[normalize-space(.)='" + text + "']");
    }

    private void click(By by) {
        wait.until(elementToBeClickable(by)).click();
    }

    private void section(String title) {
        driver.get(baseUrl);
        click(By.linkText(title));
    }

    private void search(String hint, String value) {
        By input = By.cssSelector("input[placeholder='" + hint + "']");
        visible(input).sendKeys(Keys.chord(Keys.CONTROL, "a"), value);
    }

    private void cancel() {
        visible(DIALOG).findElement(button("Отмена")).click();
        wait.until(invisibilityOfElementLocated(DIALOG));
    }

    private String occupiedBox() {
        section("Управление Ценами");
        wait.until(or(visibilityOfElementLocated(BOX),
                visibilityOfElementLocated(By.xpath("//p[.='Занятые боксы не найдены']"))));
        assertFalse(driver.findElements(BOX).isEmpty(), "Нет занятых боксов");
        return visible(BOX).getText().substring("Бокс ".length());
    }

    private void openBox(String id) {
        section("Управление Боксами");
        search("Введите номер бокса", id);
        By manage = By.xpath("//p[.='Бокс " + id + "']/../..//button[.='Управлять']");
        click(manage);
        assertEquals("Бокс " + id, visible(By.tagName("h1")).getText());
    }

    @Test
    @DisplayName("Сверка тарифа и отмена завершения аренды")
    void cancelRentTermination() {
        String id = occupiedBox();
        String price = visible(BOX).findElement(By.xpath("../p[contains(.,'₽/день')]"))
                .getText();
        openBox(id);
        assertEquals(price, visible(PRICE).getText());
        String car = visible(CAR).getText();
        assertFalse(visible(button("Удалить Бокс")).isEnabled());
        click(button("Завершить аренду"));
        String prompt = visible(DIALOG).findElement(By.tagName("p")).getText();
        assertEquals("Подтвердите действие. Завершение аренды Бокса " + id, prompt);
        cancel();
        driver.navigate().refresh();
        assertEquals(car, visible(CAR).getText());
        assertEquals(price, visible(PRICE).getText());
        assertTrue(visible(button("Завершить аренду")).isEnabled());
    }

    @Test
    @DisplayName("Поиск автомобиля у клиента и переход к его боксу")
    void findCarAndReturnToBox() {
        String id = occupiedBox();
        openBox(id);
        String car = visible(CAR).getText().substring("Авто #".length());
        section("Клиенты и Автомобили");
        String hint = "Введите номер автомобиля";
        search(hint, car + "00000000000000000000");
        visible(By.xpath("//p[.='Клиенты не найдены']"));
        search(hint, car);
        By expand = button("Показать автомобили");
        visible(expand);
        By row = By.xpath("//p[.='Автомобиль " + car + "']/../../..");
        for (WebElement toggle : driver.findElements(expand)) {
            toggle.click();
            if (driver.findElements(row).stream().anyMatch(WebElement::isDisplayed)) {
                break;
            }
        }
        WebElement vehicle = visible(row);
        assertFalse(vehicle.findElement(button("Удалить")).isEnabled());
        By badge = By.xpath(".//*[normalize-space(.)='Бокс " + id + "']");
        vehicle.findElement(badge).click();
        wait.until(urlToBe(baseUrl + "/boxes/" + id));
        assertEquals("Бокс " + id, visible(By.tagName("h1")).getText());
        assertEquals("Авто #" + car, visible(CAR).getText());
    }

    private List<String> brands() {
        return driver.findElements(BRAND).stream()
                .map(WebElement::getText).sorted().toList();
    }

    @Test
    @DisplayName("Проверка названия марки, поиск и отмена удаления")
    void brandValidationAndCancellation() {
        section("Обслуживаемые Марки");
        wait.until(or(visibilityOfElementLocated(BRAND),
                visibilityOfElementLocated(By.xpath("//p[.='Марки не найдены']"))));
        assertFalse(brands().isEmpty(), "Нужна марка для поиска");
        List<String> initial = brands();
        click(button("Добавить марку"));
        WebElement dialog = visible(DIALOG);
        WebElement input = dialog.findElement(By.tagName("input"));
        WebElement submit = dialog.findElement(button("Добавить"));
        assertFalse(submit.isEnabled());
        input.sendKeys("   ");
        assertFalse(submit.isEnabled());
        input.sendKeys(Keys.chord(Keys.CONTROL, "a"), "Selenium Test");
        wait.until(elementToBeClickable(submit));
        cancel();
        assertEquals(initial, brands());

        String name = initial.getFirst().substring("Марка ".length());
        String query = name.toLowerCase(Locale.ROOT);
        search("Введите название марки", query);
        List<String> expected = initial.stream()
                .filter(s -> s.substring(6).toLowerCase(Locale.ROOT).contains(query))
                .toList();
        wait.until(d -> brands().equals(expected));
        WebElement selected = driver.findElements(BRAND).stream()
                .filter(e -> e.getText().equals("Марка " + name)).findFirst().orElseThrow();
        selected.findElement(By.xpath("../..")).findElement(button("Удалить")).click();
        String prompt = visible(DIALOG).findElement(By.tagName("p")).getText();
        assertEquals("Подтвердите действие. Удаление марки " + name, prompt);
        cancel();
        driver.navigate().refresh();
        visible(BRAND);
        assertEquals(initial, brands());
    }

    @Test
    @DisplayName("ПМИ 3.1.10 — сведения об арендаторе и квитанции")
    void rentDetails() throws IOException {
        int checked = 0;
        for (JsonNode box : list("boxes")) {
            if (box.required("free").asBoolean()) {
                continue;
            }
            String id = box.required("id").asText();
            JsonNode rent = api("boxes/" + id).required("rentInfo");
            openBox(id);
            assertEquals("Авто #" + rent.required("carId").asText(), visible(CAR).getText());
            List<String> lines = driver.findElements(By.tagName("p")).stream()
                    .filter(WebElement::isDisplayed).map(WebElement::getText).toList();
            for (String key : List.of("clientFullName", "brandName", "receiptNumber")) {
                assertTrue(lines.contains(rent.required(key).asText()), "Бокс " + id + ": " + key);
            }
            if (rent.hasNonNull("clientAddress")) {
                assertTrue(lines.contains(rent.get("clientAddress").asText()), "Адрес в боксе " + id);
            }
            String dates = rent.required("startDate").asText() + " — " + rent.required("endDate").asText();
            assertTrue(lines.contains(dates), "Даты аренды бокса " + id);
            String price = rent.required("pricePerDay").decimalValue().stripTrailingZeros().toPlainString();
            assertEquals(price + " ₽/день", visible(PRICE).getText());
            checked++;
        }
        assertTrue(checked > 0, "Нет занятого бокса для проверки карточки");
    }
}
