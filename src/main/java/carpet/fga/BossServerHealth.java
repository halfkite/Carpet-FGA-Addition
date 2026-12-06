package carpet.fga;
//#if MC >= 26.3
//$$ import java.util.UUID;
//$$ import carpet.fga.mixin.WitherBossEventAccessor;
//$$ import carpet.fga.mixin.DragonFightBossEventAccessor;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.world.entity.boss.wither.WitherBoss;
//$$ public final class BossServerHealth {
//$$     private BossServerHealth() {}
//$$     public static HalfMasaSupportPayloads.HealthResult find(ServerPlayer player, UUID bossId) {
//$$         if (!player.level().getServer().isSameThread()) throw new IllegalStateException("Boss health requires server thread");
//$$         for (var entity : player.level().getAllEntities())
//$$             if (entity instanceof WitherBoss wither) {
//$$                 var event = ((WitherBossEventAccessor)wither).fga$bossEvent();
//$$                 if (event.getId().equals(bossId) && event.getPlayers().contains(player))
//$$                     return new HalfMasaSupportPayloads.HealthResult(bossId, wither.getHealth(), wither.getMaxHealth());
//$$             }
//$$         var fight = player.level().getDragonFight();
//$$         if (fight != null) {
//$$             var event = ((DragonFightBossEventAccessor)fight).fga$bossEvent();
//$$             if (event.getId().equals(bossId) && event.getPlayers().contains(player))
//$$                 for (var dragon : player.level().getDragons())
//$$                     // 2026-12-05T19:26+08:00 重构：用原版战斗 UUID 区分当前末影龙和同维度的其他龙
//$$                     if (dragon.getUUID().equals(fight.dragonUUID()))
//$$                         return new HalfMasaSupportPayloads.HealthResult(bossId, dragon.getHealth(), dragon.getMaxHealth());
//$$         }
//$$         return new HalfMasaSupportPayloads.HealthResult(bossId, 0, 0);
//$$     }
//$$ }
//#endif
