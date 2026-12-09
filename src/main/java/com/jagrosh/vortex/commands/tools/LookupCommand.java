/*
 * Copyright 2016-2021 John Grosh (jagrosh).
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
package com.jagrosh.vortex.commands.tools;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.utils.FormatUtil;
import java.time.format.DateTimeFormatter;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Invite;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * このサーバーにいないユーザーや、招待リンクの行き先のサーバーを、IDや招待コードから調べる。
 */
public class LookupCommand extends ModeratorCommand
{
    private final static String USER_OPTION = "user";
    private final static String INVITE_OPTION = "invite";
    private final static String LINESTART = "▫"; // ▫
    private final static DateTimeFormatter DATE_FORMAT = DateTimeFormatter.RFC_1123_DATE_TIME;
    
    public LookupCommand(Vortex vortex)
    {
        super(vortex, Permission.MESSAGE_MANAGE);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("lookup", "Looks up a user by ID or the server behind an invite")
                .addOption(OptionType.USER, USER_OPTION, "User to look up (any user by ID)", false)
                .addOption(OptionType.STRING, INVITE_OPTION, "Invite code or link", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        User user = event.getOption(USER_OPTION, OptionMapping::getAsUser);
        String invite = event.getOption(INVITE_OPTION, OptionMapping::getAsString);
        if((user == null) == (invite == null))
        {
            event.reply(Replies.error(t.text("lookup.oneRequired"))).setEphemeral(true).queue();
            return;
        }
        if(user != null)
        {
            event.reply(Replies.success(t.text("lookup.userTitle", FormatUtil.formatFullUser(user)))).setEmbeds(describe(t, user)).queue();
            return;
        }
        event.deferReply().queue();
        Invite.resolve(event.getJDA(), inviteCode(invite), true).queue(
                resolved -> event.getHook().sendMessage(Replies.success(t.text("lookup.inviteTitle", resolved.getCode())))
                        .setEmbeds(describe(t, resolved)).queue(), 
                failure -> event.getHook().sendMessage(Replies.error(t.text("lookup.inviteNotFound"))).queue());
    }
    
    /**
     * @return 「https://discord.gg/abc」「discord.com/invite/abc」のようなリンクなら、最後の招待コードの部分
     */
    private static String inviteCode(String inviteOrLink)
    {
        String trimmed = inviteOrLink.trim();
        while(trimmed.endsWith("/"))
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        return trimmed.substring(trimmed.lastIndexOf('/') + 1);
    }
    
    private static MessageEmbed describe(Localizer t, User user)
    {
        String info = LINESTART + "ID: **" + user.getId() + "**\n"
                + (user.getGlobalName() == null ? "" : LINESTART + t.text("info.user.displayName", FormatUtil.formatName(user.getGlobalName())) + "\n")
                + LINESTART + t.text("info.user.accountCreation", user.getTimeCreated().format(DATE_FORMAT)) + "\n"
                + LINESTART + t.text("lookup.bot", t.text(user.isBot() ? "info.yes" : "info.no"));
        return new EmbedBuilder().setThumbnail(user.getEffectiveAvatarUrl()).setDescription(info).build();
    }
    
    private static MessageEmbed describe(Localizer t, Invite invite)
    {
        Invite.Guild guild = invite.getGuild();
        if(guild == null)
            return new EmbedBuilder().setDescription(t.text("lookup.notServerInvite")).build();
        StringBuilder info = new StringBuilder(LINESTART + t.text("lookup.server", FormatUtil.formatName(guild.getName()), guild.getId()));
        info.append("\n" + LINESTART).append(t.text("info.creation", guild.getTimeCreated().format(DATE_FORMAT)));
        info.append("\n" + LINESTART).append(t.text("lookup.members", guild.getMemberCount(), guild.getOnlineCount()));
        if(invite.getChannel() != null)
            info.append("\n" + LINESTART).append(t.text("lookup.channel", FormatUtil.formatName(invite.getChannel().getName()), invite.getChannel().getId()));
        if(invite.getInviter() != null)
            info.append("\n" + LINESTART).append(t.text("lookup.inviter", FormatUtil.formatFullUser(invite.getInviter())));
        return new EmbedBuilder().setThumbnail(guild.getIconUrl()).setDescription(info.toString()).build();
    }
}
