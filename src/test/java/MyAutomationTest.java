import analyzer.NetworkInterceptor;
import analyzer.ReportGenerator;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.time.Duration;

public class MyAutomationTest {

    WebDriver driver;
    NetworkInterceptor interceptor;

    @BeforeClass
    public void setup() {
        ReportGenerator.cleanOldReport();
        driver = new ChromeDriver();
        driver.manage().window().maximize();

        // Start the listener
        interceptor = new NetworkInterceptor(driver);
        interceptor.start();
    }

    @Test
    public void testCheckoutFlow() throws InterruptedException {
        driver.get("https://www.demoblaze.com/");

        // CRITICAL FIX: Wait for the products to actually load!
        // The API 'entries' is what loads the phones on the screen.
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        wait.until(ExpectedConditions.elementToBeClickable( By.id("login2"))).click();
        // Simulate user actions for checkout flow
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("loginusername"))).sendKeys("test740740");
        driver.findElement(By.id("loginpassword")).sendKeys("ashraf123");
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[onclick=\"logIn()\"]"))).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("nameofuser")));
}
    @AfterClass
    public void tearDown() {
        // Generate the full suite of reports
        ReportGenerator.generateInteractiveReport();

        if (driver != null) {
            driver.quit();
        }
    }
}