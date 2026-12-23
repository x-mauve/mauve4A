package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class OrbitDeviceTest {

    @Test
    public void takesTheNameFromTheSettings() {
        assertEquals("Redmi K70", OrbitDevice.pick(" Redmi K70 ", "Xiaomi", "2311DRK48G"));
    }

    @Test
    public void namesTheBrandWithoutOne() {
        assertEquals("Xiaomi 2311DRK48G", OrbitDevice.pick(null, "Xiaomi", "2311DRK48G"));
        assertEquals("Xiaomi 2311DRK48G", OrbitDevice.pick("  ", "Xiaomi", "2311DRK48G"));
    }

    @Test
    public void doesNotRepeatTheBrand() {
        assertEquals("OnePlus 12", OrbitDevice.pick(null, "ONEPLUS", "OnePlus 12"));
        assertEquals("Pixel 8", OrbitDevice.pick(null, "", "Pixel 8"));
    }
}
