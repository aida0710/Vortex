/*
 * Copyright 2018 John Grosh (jagrosh).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jagrosh.vortex;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import net.dv8tion.jda.api.requests.GatewayIntent;

/**
 *
 * @author John Grosh (jagrosh)
 */
public class Constants
{
    public final static OffsetDateTime STARTUP = OffsetDateTime.now();
    public final static String SUCCESS         = Emoji.SUCCESS;
    public final static String WARNING         = Emoji.WARNING;
    public final static String ERROR           = Emoji.ERROR;
    public final static int DEFAULT_CACHE_SIZE = 8000;
    // MESSAGE_CONTENT: AutoModとメッセージログが本文を読むために必要（Developer Portalでの有効化も要る）
    public final static EnumSet<GatewayIntent> INTENTS = EnumSet.of(GatewayIntent.GUILD_MODERATION, GatewayIntent.GUILD_INVITES,
                                        GatewayIntent.GUILD_MEMBERS, GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT,
                                        GatewayIntent.GUILD_VOICE_STATES);
    
    public final static class Wiki
    {
        public final static String WIKI_BASE    = "https://github.com/jagrosh/Vortex/wiki";
        public final static String START        = WIKI_BASE + "/Getting-Started";
        public final static String LOG_TIMEZONE = WIKI_BASE + "/Log-Timezone";
        public final static String RAID_MODE    = WIKI_BASE + "/Raid-Mode";
        public final static String COMMANDS     = WIKI_BASE + "/Commands";
        public final static String AUTOMOD      = WIKI_BASE + "/Auto-Moderation";
    }
}
