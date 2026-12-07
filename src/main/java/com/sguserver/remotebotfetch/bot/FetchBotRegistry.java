/*
 * Copyright (C) 2025  Remote-Bot-Fetch-Server contributors
 * https://github.com/SGU-Server/Remote-Bot-Fetch-Server

 * Remote Bot Fetch Server is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.

 * Remote Bot Fetch Server is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.

 * You should have received a copy of the GNU General Public License
 * along with Remote Bot Fetch Server.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.sguserver.remotebotfetch.bot;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;

import carpet.patches.EntityPlayerMPFake;

import com.sguserver.remotebotfetch.rule.Settings;

/**
 * Tracks fake players that the mod hands to clients for fetching items.
 *
 * <p>
 * The client spawns those bots with Carpet's {@code /player <name> spawn}, which does not go through
 * {@link FakePlayerSpawner}. Every name the server reports back to a client is remembered here, so the join and leave
 * messages of exactly those bots can be silenced while other fake players stay visible.
 */
public final class FetchBotRegistry {
    /** How long a reported name counts as a fetch bot. Storage names can sit in the client cache for a while. */
    private static final long EXPECTED_TTL_MS = 60L * 60L * 1000L;

    private static final Map<String, Long> EXPECTED = new ConcurrentHashMap<>();
    private static final Set<UUID> ACTIVE = ConcurrentHashMap.newKeySet();

    private FetchBotRegistry() {}

    /** Remembers a bot name that was just reported to a client as a place to fetch items from. */
    public static void expect(String botName) {
        if (botName == null || botName.isEmpty()) {
            return;
        }
        long expireAt = System.currentTimeMillis() + EXPECTED_TTL_MS;
        EXPECTED.put(botName.toLowerCase(Locale.ROOT), expireAt);
        EXPECTED.entrySet().removeIf(entry -> entry.getValue() < System.currentTimeMillis());
    }

    /** True when the name belongs to a bot the mod spawns itself, so it is always a fetch bot. */
    public static boolean isFetchBotName(String botName) {
        String prefix = Settings.getItemBotPrefix;
        return botName != null && prefix != null && !prefix.isEmpty()
            && botName.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    /**
     * Called when a player joins. Returns true when the joining fake player is a fetch bot, and remembers it for its
     * whole session so the leave message is silenced as well.
     */
    public static boolean acceptJoin(ServerPlayer player) {
        if (!(player instanceof EntityPlayerMPFake)) {
            return false;
        }
        String name = player.getName().getString();
        String key = name.toLowerCase(Locale.ROOT);
        if (isFetchBotName(name)) {
            ACTIVE.add(player.getUUID());
            return true;
        }
        Long expireAt = EXPECTED.get(key);
        if (expireAt == null || expireAt < System.currentTimeMillis()) {
            return false;
        }
        EXPECTED.remove(key);
        ACTIVE.add(player.getUUID());
        return true;
    }

    /** True while this fake player is a fetch bot that joined during the current session. */
    public static boolean isFetchBot(ServerPlayer player) {
        return player instanceof EntityPlayerMPFake && ACTIVE.contains(player.getUUID());
    }

    public static void forget(ServerPlayer player) {
        ACTIVE.remove(player.getUUID());
    }
}
