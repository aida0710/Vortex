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
package com.jagrosh.vortex.commands.general;

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Emoji;
import com.jagrosh.vortex.commands.PublicCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.OtherUtil;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDAInfo;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.sharding.ShardManager;

/**
 * 情報を表示するだけの、誰でも使えるコマンド（/about /ping /serverinfo /userinfo /roleinfo）。
 */
public class InfoCommands
{
    private final static String LINESTART = "▫"; // ▫
    private final static String USER_OPTION = "user";
    private final static String ROLE_OPTION = "role";
    private final static DateTimeFormatter DATE_FORMAT = DateTimeFormatter.RFC_1123_DATE_TIME;
    
    public static List<SlashCommand> all()
    {
        return List.of(
            command("about", "Shows information about this bot", data -> {}, InfoCommands::about),
            command("ping", "Checks the bot's latency", data -> {}, InfoCommands::ping),
            command("serverinfo", "Shows information about this server", data -> {}, InfoCommands::serverInfo),
            command("userinfo", "Shows information about a member", 
                    data -> data.addOption(OptionType.USER, USER_OPTION, "Member to show (yourself if omitted)", false), InfoCommands::userInfo),
            command("roleinfo", "Shows information about a role", 
                    data -> data.addOption(OptionType.ROLE, ROLE_OPTION, "Role to show", true), InfoCommands::roleInfo)
        );
    }
    
    private static SlashCommand command(String name, String description, Consumer<SlashCommandData> options, Consumer<SlashCommandInteractionEvent> handler)
    {
        return new PublicCommand()
        {
            @Override
            public SlashCommandData data()
            {
                SlashCommandData data = guildCommand(name, description);
                options.accept(data);
                return data;
            }

            @Override
            public void execute(SlashCommandInteractionEvent event)
            {
                handler.accept(event);
            }
        };
    }
    
    private static void about(SlashCommandInteractionEvent event)
    {
        ShardManager shards = event.getJDA().getShardManager();
        String name = event.getJDA().getSelfUser().getName();
        event.reply(Emoji.VORTEX + " **All about " + name + "** " + Emoji.VORTEX)
                .setEmbeds(new EmbedBuilder()
                        .setColor(event.getGuild().getSelfMember().getColor())
                        .setDescription("Hello, I am **" + name + "**, a bot designed to keep your server safe and make moderating fast and easy!\n"
                                + "I am based on [Vortex](https://github.com/jagrosh/Vortex) by **jagrosh**, written in Java using [JDA](" + JDAInfo.GITHUB + ").\n"
                                + "Type `/` to see my commands.")
                        .addField("Stats", shards.getShardsTotal() + " Shards\n" + shards.getGuildCache().size() + " Servers", true)
                        .addField("", shards.getUserCache().size() + " Users\n" + Math.round(shards.getAverageGatewayPing()) + "ms Avg Ping", true)
                        .setFooter("Last restart", null)
                        .setTimestamp(Constants.STARTUP)
                        .build())
                .queue();
    }
    
    private static void ping(SlashCommandInteractionEvent event)
    {
        long sent = System.currentTimeMillis();
        event.reply("Ping: ...").queue(hook -> hook.editOriginal("Ping: " + (System.currentTimeMillis() - sent) 
                + "ms | Websocket: " + event.getJDA().getGatewayPing() + "ms").queue());
    }
    
    private static void serverInfo(SlashCommandInteractionEvent event)
    {
        Guild guild = event.getGuild();
        Member owner = guild.getOwner();
        long botCount = guild.getMemberCache().stream().filter(member -> member.getUser().isBot()).count();
        String info = LINESTART + "ID: **" + guild.getId() + "**\n"
                + LINESTART + "Owner: " + (owner == null ? "Unknown" : FormatUtil.formatUser(owner.getUser())) + "\n"
                + LINESTART + "Creation: **" + guild.getTimeCreated().format(DATE_FORMAT) + "**\n"
                + LINESTART + "Users: **" + guild.getMemberCount() + "** (" + botCount + " bots)\n"
                + LINESTART + "Channels: **" + guild.getTextChannelCache().size() + "** Text, **" + guild.getVoiceChannelCache().size() + "** Voice, **" 
                        + guild.getForumChannelCache().size() + "** Forum, **" + guild.getCategoryCache().size() + "** Categories\n"
                + LINESTART + "Roles: **" + guild.getRoleCache().size() + "**\n"
                + LINESTART + "Boosts: **" + guild.getBoostCount() + "**\n"
                + LINESTART + "Verification: **" + guild.getVerificationLevel().name() + "**"
                + (guild.getFeatures().isEmpty() ? "" : "\n" + LINESTART + "Features: **" + String.join("**, **", guild.getFeatures()) + "**");
        EmbedBuilder embed = new EmbedBuilder().setColor(owner == null ? null : owner.getColor()).setDescription(info);
        if(guild.getIconUrl() != null)
            embed.setThumbnail(guild.getIconUrl());
        if(guild.getSplashUrl() != null)
            embed.setImage(guild.getSplashUrl() + "?size=1024");
        event.reply(FormatUtil.filterEveryone("🖥 Information about **" + guild.getName() + "**:")).setEmbeds(embed.build()).queue(); // 🖥
    }
    
    private static void userInfo(SlashCommandInteractionEvent event)
    {
        Member member = event.getOption(USER_OPTION, event.getMember(), OptionMapping::getAsMember);
        if(member == null)
        {
            event.reply(Replies.error("That user is not a member of this server.")).setEphemeral(true).queue();
            return;
        }
        User user = member.getUser();
        StringBuilder info = new StringBuilder(LINESTART + "Discord ID: **" + user.getId() + "** ");
        user.getFlags().forEach(flag -> info.append(OtherUtil.getEmoji(flag)));
        if(user.getGlobalName() != null)
            info.append("\n" + LINESTART + "Display Name: ").append(FormatUtil.formatName(user.getGlobalName()));
        if(member.getNickname() != null)
            info.append("\n" + LINESTART + "Nickname: ").append(FormatUtil.formatName(member.getNickname()));
        String roles = member.getRoles().isEmpty() ? "None" 
                : "`" + member.getRoles().stream().map(Role::getName).collect(Collectors.joining("`, `")) + "`";
        info.append("\n" + LINESTART + "Roles: ").append(roles);
        info.append("\n" + LINESTART + "Account Creation: **").append(user.getTimeCreated().format(DATE_FORMAT)).append("**");
        long joinPosition = event.getGuild().getMemberCache().stream().filter(other -> other.getTimeJoined().isBefore(member.getTimeJoined())).count() + 1;
        info.append("\n" + LINESTART + "Server Join Date: **").append(member.getTimeJoined().format(DATE_FORMAT)).append("** `(#").append(joinPosition).append(")`");
        event.reply((user.isBot() ? Emoji.BOT : "👤") + " Information about " + FormatUtil.formatUser(user) + ":") // 👤
                .setEmbeds(new EmbedBuilder().setColor(member.getColor()).setThumbnail(member.getEffectiveAvatarUrl())
                        .setDescription(FormatUtil.filterEveryone(info.toString())).build())
                .queue();
    }
    
    private static void roleInfo(SlashCommandInteractionEvent event)
    {
        Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
        long memberCount = role.isPublicRole() ? event.getGuild().getMemberCount() 
                : event.getGuild().getMemberCache().stream().filter(member -> member.getRoles().contains(role)).count();
        String permissions = role.getPermissions().isEmpty() ? "None" 
                : "`" + role.getPermissions().stream().map(permission -> permission.getName()).collect(Collectors.joining("`, `")) + "`";
        String info = LINESTART + "ID: **" + role.getId() + "**\n"
                + LINESTART + "Creation: **" + role.getTimeCreated().format(DATE_FORMAT) + "**\n"
                + LINESTART + "Position: **" + role.getPosition() + "**\n"
                + LINESTART + "Color: **#" + String.format("%06X", role.getColors().getPrimaryRaw() & 0xFFFFFF) + "**\n"
                + LINESTART + "Mentionable: **" + role.isMentionable() + "**\n"
                + LINESTART + "Hoisted: **" + role.isHoisted() + "**\n"
                + LINESTART + "Managed: **" + role.isManaged() + "**\n"
                + LINESTART + "Members: **" + memberCount + "**\n"
                + LINESTART + "Permissions: " + permissions;
        event.reply(FormatUtil.filterEveryone("🎭 Information about **" + role.getName() + "**:")) // 🎭
                .setEmbeds(new EmbedBuilder().setColor(role.getColors().getPrimary()).setDescription(info).build())
                .queue();
    }
}
