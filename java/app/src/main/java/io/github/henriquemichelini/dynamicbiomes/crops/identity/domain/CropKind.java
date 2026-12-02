package io.github.henriquemichelini.dynamicbiomes.crops.identity.domain;

import java.util.Optional;

public enum CropKind {
    WHEAT("wheat"),
    CARROTS("carrots"),
    POTATOES("potatoes"),
    BEETROOT("beetroot"),
    COCOA("cocoa"),
    SWEET_BERRY_BUSH("sweet_berry_bush"),
    MELON_STEM("melon_stem"),
    PUMPKIN_STEM("pumpkin_stem"),
    NETHER_WART("nether_wart"),
    MELON("melon"),
    PUMPKIN("pumpkin");

    private final String policyKey;

    CropKind(String policyKey) {
        this.policyKey = policyKey;
    }

    public String policyKey() {
        return policyKey;
    }

    public static Optional<CropKind> fromPolicyKey(String policyKey) {
        for (CropKind cropKind : values()) {
            if (cropKind.policyKey.equals(policyKey)) {
                return Optional.of(cropKind);
            }
        }
        return Optional.empty();
    }
}
