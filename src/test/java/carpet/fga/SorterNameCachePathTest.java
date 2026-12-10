//#if MC <= 26.3
package carpet.fga;

//#if MC >= 1.21.10
//$$ import net.minecraft.server.players.CachedUserNameToIdResolver;
//#else
import net.minecraft.server.players.GameProfileCache;
//#endif
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class SorterNameCachePathTest {
    // 2026-12-06T17:42+08:00 回归：用真实解析器绑定自定义目录，世界目录旁的同名文件不能覆盖该路径
    @Test void usesTheFilePassedToVanilla(@TempDir Path root) throws IOException {
        Path decoy = Files.createDirectories(root.resolve("universe/worlds")).resolve("usercache.json");
        Files.writeString(decoy, "[]");
        Path actual = Files.createDirectories(root.resolve("identities")).resolve("names.json");
        Files.writeString(actual, "[]");
        //#if MC >= 1.21.10
        //$$ var resolver = new CachedUserNameToIdResolver(null, actual.toFile());
        //#else
        var resolver = new GameProfileCache(null, actual.toFile());
        //#endif
        assertEquals(actual, FakePlayerItemSortManager.vanillaCacheFile(resolver));
        assertThrows(IOException.class, () -> FakePlayerItemSortManager.vanillaCacheFile(null));
    }
}
//#endif
