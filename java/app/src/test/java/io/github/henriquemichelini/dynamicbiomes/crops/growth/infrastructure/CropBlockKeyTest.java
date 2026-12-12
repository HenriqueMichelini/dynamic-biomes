package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CropBlockKeyTest {
    @ParameterizedTest
    @CsvSource({
        "0, 0, 0",
        "-17, -64, -16",
        "15, 319, 16",
        "29999999, -2032, -29999999",
        "-29999999, 2031, 29999999"
    })
    void preservesSignedCoordinatesAcrossMinecraftWorldLimits(int x, int y, int z) {
        long key = CropBlockKey.pack(x, y, z);

        assertEquals(x, CropBlockKey.x(key));
        assertEquals(y, CropBlockKey.y(key));
        assertEquals(z, CropBlockKey.z(key));
    }
}
