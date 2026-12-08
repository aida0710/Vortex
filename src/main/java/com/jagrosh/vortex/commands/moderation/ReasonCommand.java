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
package com.jagrosh.vortex.commands.moderation;

import com.jagrosh.vortex.Vortex;
import com.jagrosh.vortex.commands.ModeratorCommand;
import com.jagrosh.vortex.commands.Replies;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * モデレーションログのケースの理由を書き換える。
 */
public class ReasonCommand extends ModeratorCommand
{
    private final static String REASON_OPTION = "reason";
    private final static String CASE_OPTION = "case";
    // ModLogger.updateCase に「理由の無い最新のケース」を探させる値
    private final static int LATEST_UNREASONED_CASE = -1;
    
    public ReasonCommand(Vortex vortex)
    {
        super(vortex, Permission.BAN_MEMBERS);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("reason", "Updates the reason of a mod log case")
                .addOption(OptionType.STRING, REASON_OPTION, "New reason", true)
                .addOptions(new OptionData(OptionType.INTEGER, CASE_OPTION, "Case number (the latest case without a reason if omitted)", false)
                        .setMinValue(1));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        String reason = event.getOption(REASON_OPTION, OptionMapping::getAsString);
        int caseNumber = event.getOption(CASE_OPTION, LATEST_UNREASONED_CASE, OptionMapping::getAsInt);
        // モデレーションログの履歴を読むので、応答を保留して別スレッドで進める
        event.deferReply().queue();
        vortex.getThreadpool().execute(() -> 
        {
            int result = vortex.getModLogger().updateCase(event.getGuild(), caseNumber, reason);
            event.getHook().sendMessage(switch(result)
            {
                case -1 -> Replies.error("No modlog is set on this server!");
                case -2 -> Replies.error("I am unable to Read, Write or retrieve History in the modlog!");
                case -3 -> Replies.error("Case `"+caseNumber+"` could not be found among the recent cases in the modlog!");
                case -4 -> Replies.error("A recent case with no reason could not be found in the modlog!");
                default -> Replies.success("Updated case **"+result+"** in "
                        +vortex.getDatabase().settings.getSettings(event.getGuild()).getModLogChannel(event.getGuild()).getAsMention());
            }).queue();
        });
    }
}
