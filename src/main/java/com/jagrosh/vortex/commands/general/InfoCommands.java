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
package com.jagrosh.vortex.commands.general;

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Emoji;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.PublicCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.i18n.Localizer;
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
    
    private final Vortex vortex;
    
    private InfoCommands(Vortex vortex)
    {
        this.vortex = vortex;
    }
    
    public static List<SlashCommand> all(Vortex vortex)
    {
        InfoCommands info = new InfoCommands(vortex);
        return List.of(
            command("about", "Shows information about this bot", data -> {}, info::about),
            command("ping", "Checks the bot's latency", data -> {}, info::ping),
            command("serverinfo", "Shows information about this server", data -> {}, info::serverInfo),
            command("userinfo", "Shows information about a member", 
                    data -> data.addOption(OptionType.USER, USER_OPTION, "Member to show (yourself if omitted)", false), info::userInfo),
            command("roleinfo", "Shows information about a role", 
                    data -> data.addOption(OptionType.ROLE, ROLE_OPTION, "Role to show", true), info::roleInfo)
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
    
    private void about(SlashCommandInteractionEvent event)
    {
        Localizer t = vortex.localizer(event.getGuild());
        ShardManager shards = event.getJDA().getShardManager();
        String name = event.getJDA().getSelfUser().getName();
        event.reply(Emoji.VORTEX + " " + t.text("about.title", name) + " " + Emoji.VORTEX)
                .setEmbeds(new EmbedBuilder()
                        .setColor(event.getGuild().getSelfMember().getColor())
                        .setDescription(t.text("about.description", name, JDAInfo.GITHUB))
                        .addField(t.text("about.stats"), t.text("about.shardsAndServers", shards.getShardsTotal(), shards.getGuildCache().size()), true)
                        .addField("", t.text("about.usersAndPing", shards.getUserCache().size(), Math.round(shards.getAverageGatewayPing())), true)
                        .setFooter(t.text("about.lastRestart"), null)
                        .setTimestamp(Constants.STARTUP)
                        .build())
                .queue();
    }
    
    private void ping(SlashCommandInteractionEvent event)
    {
        long sent = System.currentTimeMillis();
        event.reply("Ping: ...").queue(hook -> hook.editOriginal("Ping: " + (System.currentTimeMillis() - sent) 
                + "ms | Websocket: " + event.getJDA().getGatewayPing() + "ms").queue());
    }
    
    private void serverInfo(SlashCommandInteractionEvent event)
    {
        Localizer t = vortex.localizer(event.getGuild());
        Guild guild = event.getGuild();
        Member owner = guild.getOwner();
        long botCount = guild.getMemberCache().stream().filter(member -> member.getUser().isBot()).count();
        String info = LINESTART + "ID: **" + guild.getId() + "**\n"
                + LINESTART + t.text("info.server.owner", owner == null ? t.text("info.unknown") : FormatUtil.formatUser(owner.getUser())) + "\n"
                + LINESTART + t.text("info.creation", guild.getTimeCreated().format(DATE_FORMAT)) + "\n"
                + LINESTART + t.text("info.server.users", guild.getMemberCount(), botCount) + "\n"
                + LINESTART + t.text("info.server.channels", guild.getTextChannelCache().size(), guild.getVoiceChannelCache().size(), 
                        guild.getForumChannelCache().size(), guild.getCategoryCache().size()) + "\n"
                + LINESTART + t.text("info.server.roles", guild.getRoleCache().size()) + "\n"
                + LINESTART + t.text("info.server.boosts", guild.getBoostCount()) + "\n"
                + LINESTART + t.text("info.server.verification", guild.getVerificationLevel().name())
                + (guild.getFeatures().isEmpty() ? "" : "\n" + LINESTART + t.text("info.server.features", String.join("**, **", guild.getFeatures())));
        EmbedBuilder embed = new EmbedBuilder().setColor(owner == null ? null : owner.getColor()).setDescription(info);
        if(guild.getIconUrl() != null)
            embed.setThumbnail(guild.getIconUrl());
        if(guild.getSplashUrl() != null)
            embed.setImage(guild.getSplashUrl() + "?size=1024");
        event.reply(FormatUtil.filterEveryone("🖥 " + t.text("info.server.title", guild.getName()))).setEmbeds(embed.build()).queue(); // 🖥
    }
    
    private void userInfo(SlashCommandInteractionEvent event)
    {
        Localizer t = vortex.localizer(event.getGuild());
        Member member = event.getOption(USER_OPTION, event.getMember(), OptionMapping::getAsMember);
        if(member == null)
        {
            event.reply(Replies.error(t.text("info.user.notMember"))).setEphemeral(true).queue();
            return;
        }
        User user = member.getUser();
        StringBuilder info = new StringBuilder(LINESTART + "Discord ID: **" + user.getId() + "** ");
        user.getFlags().forEach(flag -> info.append(OtherUtil.getEmoji(flag)));
        if(user.getGlobalName() != null)
            info.append("\n" + LINESTART).append(t.text("info.user.displayName", FormatUtil.formatName(user.getGlobalName())));
        if(member.getNickname() != null)
            info.append("\n" + LINESTART).append(t.text("info.user.nickname", FormatUtil.formatName(member.getNickname())));
        String roles = member.getRoles().isEmpty() ? t.text("info.none") 
                : "`" + member.getRoles().stream().map(Role::getName).collect(Collectors.joining("`, `")) + "`";
        info.append("\n" + LINESTART).append(t.text("info.user.roles", roles));
        info.append("\n" + LINESTART).append(t.text("info.user.accountCreation", user.getTimeCreated().format(DATE_FORMAT)));
        long joinPosition = event.getGuild().getMemberCache().stream().filter(other -> other.getTimeJoined().isBefore(member.getTimeJoined())).count() + 1;
        info.append("\n" + LINESTART).append(t.text("info.user.joinDate", member.getTimeJoined().format(DATE_FORMAT), joinPosition));
        event.reply((user.isBot() ? Emoji.BOT : "👤") + " " + t.text("info.user.title", FormatUtil.formatUser(user))) // 👤
                .setEmbeds(new EmbedBuilder().setColor(member.getColor()).setThumbnail(member.getEffectiveAvatarUrl())
                        .setDescription(FormatUtil.filterEveryone(info.toString())).build())
                .queue();
    }
    
    private void roleInfo(SlashCommandInteractionEvent event)
    {
        Localizer t = vortex.localizer(event.getGuild());
        Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
        long memberCount = role.isPublicRole() ? event.getGuild().getMemberCount() 
                : event.getGuild().getMemberCache().stream().filter(member -> member.getRoles().contains(role)).count();
        String permissions = role.getPermissions().isEmpty() ? t.text("info.none") 
                : "`" + role.getPermissions().stream().map(permission -> permission.getName()).collect(Collectors.joining("`, `")) + "`";
        String info = LINESTART + "ID: **" + role.getId() + "**\n"
                + LINESTART + t.text("info.creation", role.getTimeCreated().format(DATE_FORMAT)) + "\n"
                + LINESTART + t.text("info.role.position", role.getPosition()) + "\n"
                + LINESTART + t.text("info.role.color", String.format("#%06X", role.getColors().getPrimaryRaw() & 0xFFFFFF)) + "\n"
                + LINESTART + t.text("info.role.mentionable", yesNo(t, role.isMentionable())) + "\n"
                + LINESTART + t.text("info.role.hoisted", yesNo(t, role.isHoisted())) + "\n"
                + LINESTART + t.text("info.role.managed", yesNo(t, role.isManaged())) + "\n"
                + LINESTART + t.text("info.role.members", memberCount) + "\n"
                + LINESTART + t.text("info.role.permissions", permissions);
        event.reply(FormatUtil.filterEveryone("🎭 " + t.text("info.role.title", role.getName()))) // 🎭
                .setEmbeds(new EmbedBuilder().setColor(role.getColors().getPrimary()).setDescription(info).build())
                .queue();
    }
    
    private static String yesNo(Localizer t, boolean value)
    {
        return t.text(value ? "info.yes" : "info.no");
    }
}
