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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.commands.SlashCommand;
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.database.managers.AutomodManager;
import com.jagrosh.vortex.database.managers.GuildToggleManager.GuildToggle;
import com.jagrosh.vortex.database.managers.ProtectionManager;
import com.jagrosh.vortex.database.managers.ProtectionManager.ProtectionSettings;
import com.jagrosh.vortex.i18n.Localizer;
import java.util.List;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * サーバーを守るための設定のコマンド（参加時の検査、ハニーポット、サーバー破壊の検知、Botの追加の対処）。
 */
public final class ProtectionCommands
{
    // アカウントの古さの上限（1年）。これより古さを求める設定は、ほぼ全員を弾くので受け付けない
    private final static int MAX_ACCOUNT_AGE_HOURS = 365 * 24;
    // 1分の間の操作の数として設定できる範囲。少なすぎると、ふだんの管理の作業で知らせが出る
    private final static int MIN_NUKE_ALERT_ACTIONS = 3;
    private final static int MAX_NUKE_ALERT_ACTIONS = 100;
    
    private ProtectionCommands() {}
    
    public static List<SlashCommand> all(Vortex vortex)
    {
        return List.of(new JoinGateCommand(vortex), new HoneypotCommand(vortex), new NukeAlertCommand(vortex), new BotGateCommand(vortex));
    }
    
    private static class JoinGateCommand extends AdminCommand
    {
        private final static String ACCOUNT_AGE_OPTION = "account_age_hours";
        private final static String AVATAR_OPTION = "require_avatar";
        
        private JoinGateCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("joingate", "Views or sets which new accounts are kicked when they join")
                    .addOptions(new OptionData(OptionType.INTEGER, ACCOUNT_AGE_OPTION, "Kick accounts created less than this many hours ago (0 to disable)", false)
                            .setRequiredRange(0, MAX_ACCOUNT_AGE_HOURS))
                    .addOption(OptionType.BOOLEAN, AVATAR_OPTION, "Kick accounts that have no avatar", false);
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            Localizer t = text(event);
            ProtectionManager protection = vortex.getDatabase().protection;
            ProtectionSettings current = protection.getSettings(event.getGuild());
            Integer hours = event.getOption(ACCOUNT_AGE_OPTION, OptionMapping::getAsInt);
            Boolean requireAvatar = event.getOption(AVATAR_OPTION, OptionMapping::getAsBoolean);
            if(hours != null || requireAvatar != null)
                protection.setJoinGate(event.getGuild(), hours == null ? current.minAccountAgeHours() : hours, 
                        requireAvatar == null ? current.requireAvatar() : requireAvatar);
            ProtectionSettings settings = protection.getSettings(event.getGuild());
            if(!settings.hasJoinGate())
            {
                event.reply(Replies.success(t.text("joingate.off"))).queue();
                return;
            }
            StringBuilder state = new StringBuilder(t.text("joingate.on"));
            if(settings.minAccountAgeHours() > 0)
                state.append("\n").append(t.text("joingate.accountAge", settings.minAccountAgeHours()));
            if(settings.requireAvatar())
                state.append("\n").append(t.text("joingate.requireAvatar"));
            event.reply(Replies.success(state.toString())).queue();
        }
    }
    
    private static class HoneypotCommand extends AdminCommand
    {
        private final static String CHANNEL_OPTION = "channel";
        private final static String STRIKES_OPTION = "strikes";
        
        private HoneypotCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("honeypot", "Views or sets a trap channel; anyone who posts in it receives strikes")
                    .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to use as the trap", false)
                    .addOptions(new OptionData(OptionType.INTEGER, STRIKES_OPTION, "Strikes for posting in the trap channel (0 to disable)", false)
                            .setRequiredRange(0, AutomodManager.MAX_STRIKES));
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            Localizer t = text(event);
            try
            {
                event.reply(Replies.success(change(event, t))).queue();
            }
            catch(InvalidSettingException invalid)
            {
                event.reply(Replies.error(invalid.describe(t))).queue();
            }
        }
        
        private String change(SlashCommandInteractionEvent event, Localizer t)
        {
            ProtectionManager protection = vortex.getDatabase().protection;
            ProtectionSettings current = protection.getSettings(event.getGuild());
            GuildChannel channel = event.getOption(CHANNEL_OPTION, OptionMapping::getAsChannel);
            Integer strikes = event.getOption(STRIKES_OPTION, OptionMapping::getAsInt);
            if(channel == null && strikes == null)
                return current.hasHoneypot() ? t.text("honeypot.current", "<#" + current.honeypotChannelId() + ">", current.honeypotStrikes())
                        : t.text("honeypot.off");
            if(strikes != null && strikes == 0)
            {
                protection.setHoneypot(event.getGuild(), 0L, 0);
                return t.text("honeypot.off");
            }
            if(channel != null && !(channel instanceof GuildMessageChannel))
                throw new InvalidSettingException("honeypotNotMessageChannel");
            long channelId = channel == null ? current.honeypotChannelId() : channel.getIdLong();
            int newStrikes = strikes == null ? current.honeypotStrikes() : strikes;
            if(channelId == 0 || newStrikes == 0)
                throw new InvalidSettingException("honeypotIncomplete");
            if(!current.hasHoneypot() && !vortex.getDatabase().actions.hasPunishments(event.getGuild()))
                throw new InvalidSettingException("automodNeedsPunishment");
            protection.setHoneypot(event.getGuild(), channelId, newStrikes);
            return t.text("honeypot.set", "<#" + channelId + ">", newStrikes);
        }
    }
    
    private static class NukeAlertCommand extends AdminCommand
    {
        private final static String ACTIONS_OPTION = "actions";
        private final static String QUARANTINE_OPTION = "quarantine";
        
        private NukeAlertCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("nukealert", "Views or sets the alert for many destructive actions by one user")
                    .addOptions(new OptionData(OptionType.INTEGER, ACTIONS_OPTION, "Alert when one user does more than this many destructive actions in a minute (0 to disable)", false)
                            .setRequiredRange(0, MAX_NUKE_ALERT_ACTIONS))
                    .addOption(OptionType.BOOLEAN, QUARANTINE_OPTION, "Also remove dangerous roles from the user (bots are kicked) instead of only alerting", false);
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            Localizer t = text(event);
            ProtectionManager protection = vortex.getDatabase().protection;
            Integer actions = event.getOption(ACTIONS_OPTION, OptionMapping::getAsInt);
            if(actions != null && actions != 0 && actions < MIN_NUKE_ALERT_ACTIONS)
            {
                event.reply(Replies.error(t.text("nukealert.tooFew", MIN_NUKE_ALERT_ACTIONS))).queue();
                return;
            }
            if(actions != null)
                protection.setNukeAlertActions(event.getGuild(), actions);
            Boolean quarantine = event.getOption(QUARANTINE_OPTION, OptionMapping::getAsBoolean);
            if(quarantine != null)
                vortex.getDatabase().toggles.setEnabled(event.getGuild(), GuildToggle.NUKE_QUARANTINE, quarantine);
            int current = protection.getSettings(event.getGuild()).nukeAlertActions();
            if(current == 0)
            {
                event.reply(Replies.success(t.text("nukealert.off"))).queue();
                return;
            }
            boolean hasModLog = vortex.getDatabase().settings.getSettings(event.getGuild()).getModLogChannel(event.getGuild()) != null;
            boolean quarantines = vortex.getDatabase().toggles.isEnabled(event.getGuild(), GuildToggle.NUKE_QUARANTINE);
            event.reply(Replies.success(t.text("nukealert.on", current) + "\n" + t.text(quarantines ? "nukealert.quarantineOn" : "nukealert.quarantineOff")) 
                    + (hasModLog ? "" : "\n" + Replies.warning(t.text("nukealert.needsModLog")))).queue();
        }
    }
    
    private static class BotGateCommand extends AdminCommand
    {
        private final static String ENABLED_OPTION = "enabled";
        
        private BotGateCommand(Vortex vortex)
        {
            super(vortex);
        }

        @Override
        public SlashCommandData data()
        {
            return guildCommand("botgate", "Views or sets whether bots added by untrusted members are kicked")
                    .addOption(OptionType.BOOLEAN, ENABLED_OPTION, "Kick bots unless added by the owner or someone above my highest role", false);
        }

        @Override
        public void execute(SlashCommandInteractionEvent event)
        {
            Boolean enabled = event.getOption(ENABLED_OPTION, OptionMapping::getAsBoolean);
            if(enabled != null)
                vortex.getDatabase().toggles.setEnabled(event.getGuild(), GuildToggle.BOT_GATE, enabled);
            boolean current = vortex.getDatabase().toggles.isEnabled(event.getGuild(), GuildToggle.BOT_GATE);
            event.reply(Replies.success(text(event).text(current ? "botgate.on" : "botgate.off"))).queue();
        }
    }
}
