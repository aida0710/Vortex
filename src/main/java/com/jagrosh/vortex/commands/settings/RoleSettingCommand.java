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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.i18n.Localizer;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * モデレーターロール（/modrole）とミュートロール（/muterole）の設定。
 */
public class RoleSettingCommand extends AdminCommand
{
    private final static String ROLE_OPTION = "role";
    
    private final boolean mutedRole;
    
    /**
     * @param mutedRole trueならミュートロールの設定、falseならモデレーターロールの設定
     */
    public RoleSettingCommand(Vortex vortex, boolean mutedRole)
    {
        super(vortex);
        this.mutedRole = mutedRole;
    }

    @Override
    public SlashCommandData data()
    {
        return mutedRole 
                ? guildCommand("muterole", "Sets the role applied to muted users")
                        .addOption(OptionType.ROLE, ROLE_OPTION, "Role to apply when a user is muted (uses Timeouts instead if omitted)", false)
                : guildCommand("modrole", "Sets the role that can use all moderation commands")
                        .addOption(OptionType.ROLE, ROLE_OPTION, "Moderator role (removes the moderator role if omitted)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        Role role = event.getOption(ROLE_OPTION, OptionMapping::getAsRole);
        if(mutedRole)
        {
            vortex.getDatabase().settings.setMutedRole(event.getGuild(), role);
            event.reply(Replies.success(role == null ? t.text("muterole.cleared") : t.text("muterole.set", role.getName()))).queue();
        }
        else
        {
            vortex.getDatabase().settings.setModeratorRole(event.getGuild(), role);
            event.reply(Replies.success(role == null ? t.text("modrole.cleared") : t.text("modrole.set", role.getName()))).queue();
        }
    }
}
