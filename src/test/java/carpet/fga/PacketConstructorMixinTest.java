//#if MC <= 26.3
package carpet.fga;

import carpet.fga.mixin.ClientboundUpdateRecipesDeepslateMixin;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
//#if MC == 26.3
//$$ import carpet.fga.mixin.ClientboundOpenScreenPacketUnicodeProfileMixin;
//$$ import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
//#endif
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.lang.invoke.MethodType;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

final class PacketConstructorMixinTest {
    @Test void packetLoadsAfterSuperUseInstanceHandlers() throws ReflectiveOperationException {
        verifyLoad(ClientboundUpdateRecipesDeepslateMixin.class, ClientboundUpdateRecipesPacket.class);
        //#if MC == 26.3
        //$$ verifyLoad(ClientboundOpenScreenPacketUnicodeProfileMixin.class, ClientboundOpenScreenPacket.class);
        //#endif
    }

    private static void verifyLoad(Class<?> mixin, Class<?> packet) throws ReflectiveOperationException {
        int checked = 0;
        for (var handler : mixin.getDeclaredMethods()) {
            var injection = handler.getAnnotation(ModifyVariable.class);
            if (injection == null) continue;
            // Fabric's Mixin builds expose either a single At or an At array.
            Object at = injection.at();
            At[] points = at instanceof At single ? new At[]{single} : (At[]) at;
            assertEquals(1, points.length);
            assertEquals("LOAD", points[0].value());
            assertTrue(injection.argsOnly());
            assertFalse(Modifier.isStatic(handler.getModifiers()), handler.toString());
            assertEquals(1, injection.method().length);
            String target = injection.method()[0];
            assertTrue(target.startsWith("<init>"));
            var signature = MethodType.fromMethodDescriptorString(
                    target.substring("<init>".length()), packet.getClassLoader());
            packet.getDeclaredConstructor(signature.parameterArray());
            assertTrue(signature.parameterList().contains(handler.getReturnType()));
            assertArrayEquals(new Class<?>[]{handler.getReturnType()}, handler.getParameterTypes());
            checked++;
        }
        assertEquals(1, checked, mixin.getName());
    }
}
//#endif
