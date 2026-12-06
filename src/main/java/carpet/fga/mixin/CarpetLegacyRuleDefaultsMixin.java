//#if MC > 1.21.1 && MC <= 26.3
//$$ package carpet.fga.mixin;
//$$
//$$ import carpet.CarpetServer;
//$$ import carpet.api.settings.SettingsManager;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
//$$ import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$
//$$ import java.io.BufferedReader;
//$$ import java.io.BufferedWriter;
//$$ import java.io.IOException;
//$$ import java.nio.file.Files;
//$$ import java.nio.file.NoSuchFileException;
//$$ import java.nio.file.OpenOption;
//$$ import java.nio.file.Path;
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$
//$$ @Mixin(value = SettingsManager.class, remap = false)
//$$ public abstract class CarpetLegacyRuleDefaultsMixin {
//$$     // 2026-12-06T16:43+08:00 重构：Carpet 会在写回默认值时丢弃未注册规则，保留旧世界的两条 FGA 配置供支持它们的版本使用
//$$     @WrapOperation(method = "writeSettingsToConf", at = @At(value = "INVOKE",
//$$             target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"))
//$$     private BufferedWriter carpetFga$preserveLegacyRules(Path path, OpenOption[] options,
//$$                                                           Operation<BufferedWriter> open) throws IOException {
//$$         if ((Object) this != CarpetServer.settingsManager) return open.call(path, options);
//$$
//$$         List<String> preserved = new ArrayList<>();
//$$         try (BufferedReader reader = Files.newBufferedReader(path)) {
//$$             String line;
//$$             while ((line = reader.readLine()) != null) {
//$$                 String[] entry = line.stripLeading().split("\\s+", 2);
//$$                 if (entry.length == 2 && ("playerLoadDistance".equals(entry[0]) || "villagerUpgradeWhileTrading".equals(entry[0]))
//$$                         && CarpetServer.settingsManager.getCarpetRule(entry[0]) == null) {
//$$                     preserved.add(line);
//$$                 }
//$$             }
//$$         } catch (NoSuchFileException exception) {
//$$             return open.call(path, options);
//$$         }
//$$
//$$         BufferedWriter writer = open.call(path, options);
//$$         try {
//$$             for (String line : preserved) {
//$$                 writer.write(line);
//$$                 writer.newLine();
//$$             }
//$$             return writer;
//$$         } catch (IOException | RuntimeException | Error failure) {
//$$             try {
//$$                 writer.close();
//$$             } catch (IOException closeFailure) {
//$$                 failure.addSuppressed(closeFailure);
//$$             }
//$$             throw failure;
//$$         }
//$$     }
//$$ }
//#endif
