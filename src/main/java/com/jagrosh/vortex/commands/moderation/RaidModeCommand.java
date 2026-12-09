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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * レイドモード（新しく参加した人を自動でキックする状態）の表示と切り替え。
 */
public class RaidModeCommand extends ModeratorCommand
{
    private final static String STATE_OPTION = "state";
    private final static String REASON_OPTION = "reason";
    private final static String ON = "on";
    private final static String OFF = "off";
    
    public RaidModeCommand(Vortex vortex)
    {
        super(vortex, Permission.MANAGE_SERVER, Permission.KICK_MEMBERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("raidmode", "Views, enables, or disables Anti-Raid Mode")
                .addOptions(new OptionData(OptionType.STRING, STATE_OPTION, "Turn Anti-Raid Mode on or off (shows the current state if omitted)", false)
                        .addChoice(ON, ON).addChoice(OFF, OFF))
                .addOption(OptionType.STRING, REASON_OPTION, "Reason", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        boolean active = vortex.getDatabase().settings.getSettings(event.getGuild()).isInRaidMode();
        String state = event.getOption(STATE_OPTION, OptionMapping::getAsString);
        String reason = event.getOption(REASON_OPTION, OptionMapping::getAsString);
        if(state == null)
        {
            event.reply(Replies.success(t.text("raidmode.status", t.text(active ? "raidmode.active" : "raidmode.inactive")))).queue();
            return;
        }
        if(!ensureBotPermissions(event, Permission.MANAGE_SERVER, Permission.KICK_MEMBERS))
            return;
        boolean enable = state.equals(ON);
        if(enable == active)
        {
            event.reply(Replies.error(t.text(active ? "raidmode.alreadyEnabled" : "raidmode.notEnabled"))).queue();
            return;
        }
        if(enable)
        {
            vortex.getAutoMod().enableRaidMode(event.getGuild(), event.getMember(), event.getTimeCreated(), reason);
            event.reply(Replies.success(t.text("raidmode.enabled"))).queue();
        }
        else
        {
            vortex.getAutoMod().disableRaidMode(event.getGuild(), event.getMember(), event.getTimeCreated(), reason);
            event.reply(Replies.success(t.text("raidmode.disabled"))).queue();
        }
    }
}
