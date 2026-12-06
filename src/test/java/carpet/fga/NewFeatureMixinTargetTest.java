//#if MC == 26.3
//$$ package carpet.fga;
//$$
//$$ import carpet.fga.mixin.*;
//$$ import com.google.gson.JsonParser;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
//$$ import net.minecraft.world.entity.vehicle.minecart.Minecart;
//$$ import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
//$$ import net.minecraft.world.level.block.entity.BarrelBlockEntity;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.server.network.ServerGamePacketListenerImpl;
//$$ import org.junit.jupiter.api.Test;
//$$ import org.objectweb.asm.ClassReader;
//$$ import org.objectweb.asm.Type;
//$$ import org.objectweb.asm.tree.ClassNode;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.util.Annotations;
//$$ import java.util.Arrays;
//$$ import java.util.List;
//$$ import java.io.InputStreamReader;
//$$ import java.nio.charset.StandardCharsets;
//$$ import java.util.Set;
//$$ import java.util.stream.Collectors;
//$$ import static org.junit.jupiter.api.Assertions.*;
//$$
//$$ final class NewFeatureMixinTargetTest {
//$$     // 2026-12-06T14:40+08:00 回归：父类也有同签名方法，必须同时校验实际注入的类
//$$     @Test void portalChangesAreTrackedOnTheServerOverride() throws Exception {
//$$         var bytecode = new ClassNode();
//$$         try (var stream = NetherPortalStateMixin.class.getResourceAsStream("NetherPortalStateMixin.class")) {
//$$             assertNotNull(stream);
//$$             new ClassReader(stream).accept(bytecode, ClassReader.SKIP_CODE);
//$$         }
//$$         var annotation = Annotations.getInvisible(bytecode, Mixin.class);
//$$         assertNotNull(annotation);
//$$         assertEquals(List.of(Type.getType(ServerLevel.class)), Annotations.getValue(annotation, "value", false));
//$$         check(NetherPortalStateMixin.class, ServerLevel.class);
//$$     }
//$$
//$$     @Test void newInjectionSignaturesExistInTheBaselineGame() throws Exception {
//$$         check(FastEatingMixin.class, LivingEntity.class);
//$$         check(VehicleNoCrammingMixin.class, LivingEntity.class);
//$$         check(PlayerVehicleInputMixin.class, ServerPlayer.class);
//$$         check(PlayerBoatFeaturesMixin.class, AbstractBoat.class);
//$$         check(PlayerVehicleCapacityMixin.class, Entity.class);
//$$         check(PlayerMinecartInteractionMixin.class, Minecart.class);
//$$         check(DoubleBarrelCapacityMixin.class, BarrelBlockEntity.class);
//$$         check(AbnormalDisconnectNoticeMixin.class, ServerGamePacketListenerImpl.class);
//$$         check(FlatBedrockGenerationMixin.class, NoiseBasedChunkGenerator.class);
//$$         check(MobBackpackMixin.class, Mob.class);
//$$     }
//$$
//$$     @Test void allBaselineHooksRemainRequiredAndPackaged() throws Exception {
//$$         try (var stream = getClass().getResourceAsStream("/carpet-fga-addition.mixins.json")) {
//$$             assertNotNull(stream);
//$$             var config = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
//$$             assertTrue(config.get("required").getAsBoolean());
//$$             assertEquals(1, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
//$$             Set<String> mixins = java.util.stream.StreamSupport.stream(config.getAsJsonArray("mixins").spliterator(), false)
//$$                     .map(element -> element.getAsString()).collect(Collectors.toSet());
//$$             assertTrue(mixins.containsAll(Set.of("NaturalWeatherFeaturesMixin", "NaturalWorldgenFeaturesMixin",
//$$                     "FastEatingMixin", "DoubleBarrelCapacityMixin", "AbnormalDisconnectNoticeMixin",
//$$                     "FlatBedrockGenerationMixin", "PlayerVehicleInputMixin", "PlayerBoatFeaturesMixin",
//$$                     "PlayerVehicleCapacityMixin", "PlayerMinecartInteractionMixin", "PlayerMinecartJumpMixin",
//$$                     "VehicleNoCrammingMixin", "MobBackpackMixin")));
//$$         }
//$$     }
//$$
//$$     private static void check(Class<?> mixin, Class<?> target) throws Exception {
//$$         for (var method : mixin.getDeclaredMethods()) {
//$$             Inject annotation = method.getAnnotation(Inject.class);
//$$             if (annotation == null) continue;
//$$             Class<?>[] args = method.getParameterTypes();
//$$             for (String name : annotation.method()) {
//$$                 String methodName = name.split("\\(", 2)[0];
//$$                 assertNotNull(target.getDeclaredMethod(methodName, Arrays.copyOf(args, args.length - 1)));
//$$             }
//$$         }
//$$     }
//$$ }
//#endif
