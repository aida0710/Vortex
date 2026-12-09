/*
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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Action;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FormatUtil;
import java.util.List;
import java.util.Locale;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild.Ban;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * BANされているユーザーを、名前・ID・理由の一部で探す。
 */
public class BanSearchCommand extends ModeratorCommand
{
    private final static String SEARCH_OPTION = "search";
    // 1回の検索で調べるBANの上限。BANの一覧は1000件ずつしか取れないので、応答が遅くなりすぎない範囲にする
    private final static int MAX_BANS_SEARCHED = 5000;
    // 1つのメッセージに収まるよう、表示する件数を絞る
    private final static int MAX_BANS_SHOWN = 15;
    // 理由が長いと1件で画面を占めるので、途中で切る
    private final static int MAX_REASON_LENGTH = 100;
    
    public BanSearchCommand(Vortex vortex)
    {
        super(vortex, Permission.BAN_MEMBERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("bans", "Searches the banned users of this server")
                .addOption(OptionType.STRING, SEARCH_OPTION, "Part of a name, an ID, or a reason (lists bans from the start if omitted)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(!ensureBotPermissions(event, Permission.BAN_MEMBERS))
            return;
        String search = event.getOption(SEARCH_OPTION, OptionMapping::getAsString);
        event.deferReply().queue();
        event.getGuild().retrieveBanList().takeAsync(MAX_BANS_SEARCHED).whenComplete((bans, failure) -> 
        {
            if(failure != null)
                event.getHook().sendMessage(Replies.error(text(event).text("bans.failed"))).queue();
            else
                event.getHook().sendMessage(FormatUtil.filterEveryone(describe(event, bans, search))).queue();
        });
    }
    
    private String describe(SlashCommandInteractionEvent event, List<Ban> bans, String search)
    {
        Localizer t = text(event);
        List<Ban> found = search == null ? bans : bans.stream().filter(ban -> matches(ban, search)).toList();
        if(found.isEmpty())
            return Replies.warning(t.text(search == null ? "bans.none" : "bans.noMatch", search));
        StringBuilder list = new StringBuilder(Replies.success(search == null 
                ? t.text("bans.title", found.size()) : t.text("bans.titleSearch", found.size(), search)));
        for(Ban ban: found.subList(0, Math.min(found.size(), MAX_BANS_SHOWN)))
        {
            String line = "\n" + Action.BAN.getEmoji() + " " + FormatUtil.formatFullUser(ban.getUser()) + remaining(event, ban, t)
                    + (ban.getReason() == null ? "" : "\n> " + shortened(ban.getReason()));
            if(list.length() + line.length() > Message.MAX_CONTENT_LENGTH - MAX_REASON_LENGTH)
                break;
            list.append(line);
        }
        if(found.size() > MAX_BANS_SHOWN)
            list.append("\n").append(t.text("bans.more", found.size() - MAX_BANS_SHOWN));
        if(bans.size() >= MAX_BANS_SEARCHED)
            list.append("\n").append(t.text("bans.searchLimit", MAX_BANS_SEARCHED));
        return list.toString();
    }
    
    private static boolean matches(Ban ban, String search)
    {
        String wanted = search.toLowerCase(Locale.ROOT);
        return ban.getUser().getId().equals(search)
                || ban.getUser().getName().toLowerCase(Locale.ROOT).contains(wanted)
                || (ban.getUser().getGlobalName() != null && ban.getUser().getGlobalName().toLowerCase(Locale.ROOT).contains(wanted))
                || (ban.getReason() != null && ban.getReason().toLowerCase(Locale.ROOT).contains(wanted));
    }
    
    /**
     * @return 期限つきのBANなら、残り時間の表記。無期限なら空文字
     */
    private String remaining(SlashCommandInteractionEvent event, Ban ban, Localizer t)
    {
        int seconds = vortex.getDatabase().tempbans.secondsUntilUnban(event.getGuild(), ban.getUser().getIdLong());
        return seconds == 0 || seconds == Integer.MAX_VALUE ? "" : " " + t.text("bans.remaining", FormatUtil.secondsToTimeCompact(seconds));
    }
    
    private static String shortened(String reason)
    {
        String oneLine = reason.replace('\n', ' ');
        return oneLine.length() <= MAX_REASON_LENGTH ? oneLine : oneLine.substring(0, MAX_REASON_LENGTH) + "…";
    }
}
