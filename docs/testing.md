# Testing Strategy for SnapReturn

This document outlines the testing strategy, frameworks, and commands for the SnapReturn app.

## Frameworks
* **Unit Testing**: JUnit 4
* **Mocking**: MockK for Kotlin
* **Coroutines**: `kotlinx-coroutines-test` and `Turbine` for Flow testing.
* **UI Testing**: Compose UI Test (`androidx.compose.ui.test`), Espresso, and Hilt Testing (`hilt-android-testing`).
* **Dependency Injection**: Hilt (Used in App, test runner `HiltTestRunner` used for UI tests).

## Types of Tests

### Unit Tests
Unit tests focus on isolated business logic and ViewModels.
* **Location**: `app/src/test/java/com/davidkirsch/snapreturn/`
* **Run command**: `./gradlew testDebugUnitTest`

### UI/Integration Tests
UI tests cover the Compose screens and end-to-end integration across multiple components using a real/test context.
* **Location**: `app/src/androidTest/java/com/davidkirsch/snapreturn/`
* **Test Runner**: `com.davidkirsch.snapreturn.HiltTestRunner`
* **Run command**: `./gradlew connectedDebugAndroidTest`

## Writing UI Tests
If you need to add UI tests, ensure you annotate your test class with `@HiltAndroidTest` and apply the `HiltAndroidRule`. The `AppRegressionTest.kt` serves as the baseline for the application's E2E regression suite.

```kotlin
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MyComposeTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()
    
    @Before
    fun init() { hiltRule.inject() }
    
    // ...
}
```
