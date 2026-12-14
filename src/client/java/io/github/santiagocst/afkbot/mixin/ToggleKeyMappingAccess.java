package io.github.santiagocst.afkbot.mixin;

import net.minecraft.client.ToggleKeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ToggleKeyMapping.class)
public interface ToggleKeyMappingAccess {
    @Accessor("releasedByScreenWhenDown")
    void afkbot$setRestoreOnScreenClose(boolean restore);
}
