/*
 * Copyright 2018 John Grosh (jagrosh).
 * Copyright 2026 Masaki Aida.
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

/**
 * 表示に使う絵文字。どのサーバーでも表示できるよう、Unicodeの絵文字だけを使う。
 *
 * @author John Grosh (john.a.grosh@gmail.com)
 */
public class Emoji
{
    // vortex general icons
    public final static String VORTEX   = "🌀"; // 🌀
    public final static String SUCCESS  = "✅"; // ✅
    public final static String WARNING  = "⚠️"; // ⚠️
    public final static String ERROR    = "❌"; // ❌
    
    // bot
    public final static String BOT          = "🤖"; // 🤖
    public final static String BOT_VERIFIED = "🤖☑️"; // 🤖☑️
    public final static String BOT_SYSTEM   = "⚙️"; // ⚙️
    
    // badges
    public final static String BADGE_BUG_HUNTER           = "🐛"; // 🐛
    public final static String BADGE_EARLY_SUPPORTER      = "🌱"; // 🌱
    public final static String BADGE_HYPESQUAD            = "🎉"; // 🎉
    public final static String BADGE_HYPESQUAD_BALANCE    = "⚖️"; // ⚖️
    public final static String BADGE_HYPESQUAD_BRAVERY    = "🛡️"; // 🛡️
    public final static String BADGE_HYPESQUAD_BRILLIANCE = "💡"; // 💡
    public final static String BADGE_PARTNER              = "🤝"; // 🤝
    public final static String BADGE_STAFF                = "🔧"; // 🔧
    public final static String BADGE_VERIFIED_DEVELOPER   = "💻"; // 💻
    public final static String BADGE_CERTIFIED_MODERATOR  = "👮"; // 👮
    
    // logs
    public final static String VOICE_JOIN   = "🔊"; // 🔊
    public final static String VOICE_LEAVE  = "🔇"; // 🔇
    public final static String VOICE_CHANGE = "🔀"; // 🔀
    public final static String GIF_AVATAR   = "🎞️"; // 🎞️
}
