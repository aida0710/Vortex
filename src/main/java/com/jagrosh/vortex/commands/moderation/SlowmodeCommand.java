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
import com.jagrosh.vortex.utils.FormatUtil;
import com.jagrosh.vortex.utils.LogUtil;
import com.jagrosh.vortex.utils.OtherUtil;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.channel.attribute.ISlowmodeChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/**
 * このチャンネルのスローモードの表示と設定。期間を指定すると、期間が過ぎたら自動で解除する。
 */
public class SlowmodeCommand extends ModeratorCommand
{
    private final static String INTERVAL_OPTION = "interval";
    private final static String DURATION_OPTION = "duration";
    private final static int SECONDS_PER_MINUTE = 60;
    // 自分が行ったスローモードの変更のイベントが、Gatewayから届くのを待つ秒数
    private final static int OWN_UPDATE_EVENT_WAIT_SECONDS = 10;
    
    public SlowmodeCommand(Vortex vortex)
    {
        super(vortex, Permission.MANAGE_CHANNEL);
    }

    @Override
    public SlashCommandData data()
    {
        return guildCommand("slowmode", "Views or sets slowmode in this channel")
                .addOption(OptionType.STRING, INTERVAL_OPTION, "Time between messages, such as 10s or 5m; 0 or off to disable (shows the current state if omitted)", false)
                .addOption(OptionType.STRING, DURATION_OPTION, "How long to keep slowmode on, such as 30m or 2h (until disabled if omitted)", false);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event)
    {
        Localizer t = text(event);
        if(!(event.getGuildChannel() instanceof ISlowmodeChannel channel))
        {
            event.reply(Replies.error(t.text("slowmode.unavailable"))).setEphemeral(true).queue();
            return;
        }
        String intervalText = event.getOption(INTERVAL_OPTION, OptionMapping::getAsString);
        if(intervalText == null)
        {
            event.reply(currentState(t, channel)).queue();
            return;
        }
        if(!ensureBotPermissions(event, Permission.MANAGE_CHANNEL))
            return;
        if(intervalText.equals("0") || intervalText.equalsIgnoreCase("off"))
        {
            vortex.getDatabase().tempslowmodes.clearSlowmode(channel.getIdLong());
            channel.getManager().setSlowmode(0).reason(LogUtil.auditReasonFormat(event.getMember(), "Disabled slowmode")).queue();
            event.reply(Replies.success(t.text("slowmode.disabledNow"))).queue();
            return;
        }
        int interval = OtherUtil.parseTime(intervalText);
        if(interval <= 0 || interval > ISlowmodeChannel.MAX_SLOWMODE)
        {
            event.reply(Replies.error(t.text("slowmode.intervalRange", FormatUtil.secondsToTimeCompact(ISlowmodeChannel.MAX_SLOWMODE))))
                    .setEphemeral(true).queue();
            return;
        }
        String durationText = event.getOption(DURATION_OPTION, OptionMapping::getAsString);
        int duration = durationText == null ? 0 : OtherUtil.parseTime(durationText);
        if(durationText != null && duration <= 0)
        {
            event.reply(Replies.error(t.text("slowmode.invalidDuration"))).setEphemeral(true).queue();
            return;
        }
        channel.getManager().setSlowmode(interval)
                .reason(LogUtil.auditReasonFormat(event.getMember(), duration/SECONDS_PER_MINUTE, "Enabled slowmode"))
                .queue(success -> 
                {
                    if(duration <= 0)
                        return;
                    // スローモードが変わると解除の予約は消える（Listener）。自分の設定変更のイベントが届いたあとで予約を記録する
                    vortex.getThreadpool().schedule(
                            () -> vortex.getDatabase().tempslowmodes.setSlowmode(channel.getIdLong(), Instant.now().plus(duration, ChronoUnit.SECONDS)),
                            OWN_UPDATE_EVENT_WAIT_SECONDS, TimeUnit.SECONDS);
                });
        event.reply(Replies.success(t.text("slowmode.enabledNow", FormatUtil.secondsToTimeCompact(interval), 
                duration > 0 ? t.text("duration.for", FormatUtil.secondsToTimeCompact(duration)) : ""))).queue();
    }
    
    private String currentState(Localizer t, ISlowmodeChannel channel)
    {
        int interval = channel.getSlowmode();
        if(interval <= 0)
            return t.text("slowmode.isDisabled");
        int remaining = vortex.getDatabase().tempslowmodes.timeUntilDisableSlowmode(channel.getIdLong());
        return t.text("slowmode.isEnabled", FormatUtil.secondsToTimeCompact(interval), 
                remaining > 0 ? t.text("duration.for", FormatUtil.secondsToTimeCompact(remaining)) : "");
    }
}
