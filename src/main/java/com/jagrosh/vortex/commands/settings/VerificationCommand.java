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
import com.jagrosh.vortex.config.InvalidSettingException;
import com.jagrosh.vortex.i18n.Localizer;
import com.jagrosh.vortex.verification.VerificationService;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * Webページでの認証の設定。認証に通った人に付けるロールを決め、認証ページへのボタンをチャンネルに置く。
 */
public class VerificationCommand extends AdminCommand
{
    private final static String ROLE_OPTION = "role";
    private final static String CHANNEL_OPTION = "channel";
    
    public VerificationCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("verification", "Configures verification on a web page").addSubcommands(
                new SubcommandData("status", "Shows whether verification is enabled"),
                new SubcommandData("role", "Enables verification and sets the role given to members who pass it")
                        .addOption(OptionType.ROLE, ROLE_OPTION, "Role to give to verified members", true),
                new SubcommandData("off", "Disables verification"),
                new SubcommandData("panel", "Posts a message with a button that opens the verification page")
                        .addOption(OptionType.CHANNEL, CHANNEL_OPTION, "Channel to post the message in (this channel if omitted)", false));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        try
        {
            switch(event.getSubcommandName())
            {
                case "role" -> 
                {
                    Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
                    vortex.getGuildConfigService().setVerificationRole(event.getGuild(), role);
                    event.reply(Replies.success(t.text("verification.roleSet", role.getName()))).queue();
                }
                case "off" -> 
                {
                    vortex.getGuildConfigService().setVerificationRole(event.getGuild(), null);
                    event.reply(Replies.success(t.text("verification.off"))).queue();
                }
                case "panel" -> postPanel(event);
                default -> 
                {
                    Role role = vortex.getVerificationService().roleOf(event.getGuild());
                    event.reply(Replies.success(role == null ? t.text("verification.off") 
                            : t.text("verification.status", role.getName(), verificationUrl(event)))).queue();
                }
            }
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.describe(t))).queue();
        }
    }
    
    private void postPanel(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        if(vortex.getVerificationService().roleOf(event.getGuild()) == null)
            throw new InvalidSettingException("verificationNotEnabled");
        GuildChannel channel = event.getOption(CHANNEL_OPTION, event.getGuildChannel(), OptionMapping::getAsChannel);
        if(!(channel instanceof GuildMessageChannel target) || !target.canTalk())
            throw new InvalidSettingException("verificationPanelChannel");
        target.sendMessage(t.text("verification.panel", event.getGuild().getName(), VerificationService.RECORD_RETENTION.toDays()))
                .setComponents(ActionRow.of(Button.link(verificationUrl(event), t.text("verification.panelButton"))))
                .queue(sent -> event.reply(Replies.success(t.text("verification.panelPosted", target.getAsMention()))).setEphemeral(true).queue(), 
                        failure -> event.reply(Replies.error(t.text("verification.panelFailed"))).setEphemeral(true).queue());
    }
    
    private String verificationUrl(SlashCommandInteractionEvent event)
    {
        return vortex.getWebConfig().publicUrl() + "/verify/" + event.getGuild().getId();
    }
}
