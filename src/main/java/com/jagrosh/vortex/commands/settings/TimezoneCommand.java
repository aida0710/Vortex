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
package com.jagrosh.vortex.commands.settings;

import com.jagrosh.vortex.Constants;
import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.AdminCommand;
import com.jagrosh.vortex.commands.Replies;
import com.jagrosh.vortex.config.InvalidSettingException;
import java.time.ZoneId;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * ログの時刻に使うタイムゾーンを設定する。
 */
public class TimezoneCommand extends AdminCommand
{
    private final static String ZONE_OPTION = "zone";
    
    public TimezoneCommand(Vortex vortex)
    {
        super(vortex);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("timezone", "Sets the timezone used for times in logs")
                .addOption(OptionType.STRING, ZONE_OPTION, "Timezone such as Asia/Tokyo or UTC+9 (resets to the default if omitted)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        try
        {
            ZoneId zone = vortex.getGuildConfigService().setTimezone(event.getGuild(), event.getOption(ZONE_OPTION, OptionMapping::getAsString));
            event.reply(Replies.success(zone == null ? "The log timezone has been reset." : "The log timezone has been set to `"+zone.getId()+"`")).queue();
        }
        catch(InvalidSettingException invalid)
        {
            event.reply(Replies.error(invalid.getMessage()+" See <"+Constants.Wiki.LOG_TIMEZONE+"> for a full list.")).setEphemeral(true).queue();
        }
    }
}
