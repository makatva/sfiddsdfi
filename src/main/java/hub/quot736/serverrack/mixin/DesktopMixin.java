package hub.quot736.serverrack.mixin;

import com.mrcrayfish.furniture.refurbished.computer.client.Desktop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The desktop wraps after 7 icons but only 5 fit on screen, which hides the Messenger. */
@Mixin(value = Desktop.class, remap = false)
public class DesktopMixin {
    @ModifyConstant(method = "lambda$update$0", constant = @Constant(intValue = 7), require = 0)
    private static int serverRackBridge$iconsPerRow(int original) {
        return 5;
    }
}
