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
package com.jagrosh.vortex.commands.automod;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import java.util.List;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * AutoModの対象から外すロールとチャンネルの追加・削除・一覧。
 */
public class IgnoreCommand extends AdminCommand
{
    private final static String ROLE_OPTION = "role";
    private final static String CHANNEL_OPTION = "channel";
    // この権限を持つロールの人は、設定に関係なくAutoModの対象にならない
    private final static List<Permission> ELEVATED_PERMISSIONS = List.of(Permission.ADMINISTRATOR, Permission.MANAGE_SERVER, 
            Permission.BAN_MEMBERS, Permission.KICK_MEMBERS, Permission.MESSAGE_MANAGE);
    
    public IgnoreCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("ignore", "Sets roles and channels the automod ignores").addSubcommands(
            new SubcommandData("add", "Makes the automod ignore a role or a channel")
                    .addOption(OptionType.ROLE, ROLE_OPTION, "Role to ignore", false)
                    .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to ignore (threads and posts inside it are ignored too)", false),
            new SubcommandData("remove", "Stops ignoring a role or a channel")
                    .addOption(OptionType.ROLE, ROLE_OPTION, "Role to stop ignoring", false)
                    .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to stop ignoring", false),
            new SubcommandData("list", "Shows what the automod ignores")
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        if(event.getSubcommandName().equals("list"))
        {
            event.replyEmbeds(ignoreList(event.getGuild())).queue();
            return;
        }
        boolean adding = event.getSubcommandName().equals("add");
        Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
        GuildChannel channel = event.getOption(CHANNEL_OPTION, OptionMapping::getAsChannel);
        if(role == null && channel == null)
        {
            event.reply(Replies.error("Please include a role or a channel.")).setEphemeral(true).queue();
            return;
        }
        StringBuilder message = new StringBuilder();
        if(role != null)
            message.append(adding ? ignore(role) : unignore(role));
        if(channel != null)
            message.append(message.length() == 0 ? "" : "\n").append(adding ? ignore(channel) : unignore(channel));
        event.reply(message.toString()).queue();
    }
    
    private String ignore(Role role)
    {
        vortex.getDatabase().ignores.ignore(role);
        return Replies.success("Automod is now ignoring role `"+role.getName()+"`");
    }
    
    private String ignore(GuildChannel channel)
    {
        vortex.getDatabase().ignores.ignore(channel);
        return Replies.success("Automod is now ignoring channel "+channel.getAsMention());
    }
    
    private String unignore(Role role)
    {
        if(vortex.getDatabase().ignores.unignore(role))
            return Replies.success("Automod is no longer ignoring role `"+role.getName()+"`");
        return Replies.error("Automod was not ignoring role `"+role.getName()+"`")
                + "\n" + Replies.warning("If this role is still listed in `/ignore list`:"
                + "\n`[can't interact]` - the role is above my highest role; try moving my role higher"
                + "\n`[elevated perms]` - the role has one of the following permissions: Kick Members, Ban Members, Manage Server, Manage Messages, Administrator");
    }
    
    private String unignore(GuildChannel channel)
    {
        return vortex.getDatabase().ignores.unignore(channel) 
                ? Replies.success("Automod is no longer ignoring channel "+channel.getAsMention())
                : Replies.error("Automod was not already ignoring "+channel.getAsMention()+"!");
    }
    
    /**
     * 設定で無視しているものに加えて、設定に関係なく対象外になるロール（Botより上、強い権限を持つ）も並べる。
     */
    private MessageEmbed ignoreList(Guild guild)
    {
        List<Role> ignoredRoles = vortex.getDatabase().ignores.getIgnoredRoles(guild);
        StringBuilder list = new StringBuilder();
        for(Role role: guild.getRoles())
        {
            if(ignoredRoles.contains(role))
                list.append("\n").append(role.getAsMention());
            else if(!guild.getSelfMember().canInteract(role))
                list.append("\n").append(role.getAsMention()).append(" [can't interact]");
            else if(ELEVATED_PERMISSIONS.stream().anyMatch(role.getPermissions()::contains))
                list.append("\n").append(role.getAsMention()).append(" [elevated perms]");
        }
        vortex.getDatabase().ignores.getIgnoredChannels(guild).forEach(channel -> list.append("\n").append(channel.getAsMention()));
        String description = list.length() > MessageEmbed.DESCRIPTION_MAX_LENGTH 
                ? list.substring(0, MessageEmbed.DESCRIPTION_MAX_LENGTH - 3) + "..." : list.toString();
        return new EmbedBuilder().setColor(guild.getSelfMember().getColor()).setTitle("Automod Ignores").setDescription(description).build();
    }
}
