package io.github.santiagocst.afkbot.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccess {
    @Accessor("isDown")
    void afkbot$setDownDirect(boolean down);

    @Accessor("clickCount")
    int afkbot$getClickCount();

    @Accessor("clickCount")
    void afkbot$setClickCount(int count);
}
