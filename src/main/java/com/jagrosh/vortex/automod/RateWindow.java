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
package com.jagrosh.vortex.automod;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 「直近の何秒かに、ある人が何個送ったか」を数える。添付ファイルやメッセージの連投の判定に使う。
 */
public class RateWindow
{
    // 覚えている人がこの数を超えたら、古くなった記録を捨てる（Botが長く動いても増え続けないようにする）
    private final static int CLEANUP_SIZE = 5000;
    
    private record Sent(long timeMillis, int amount) {}
    
    private final long windowMillis;
    private final Map<String, Deque<Sent>> sentBySender = new HashMap<>();
    
    public RateWindow(long windowMillis)
    {
        this.windowMillis = windowMillis;
    }
    
    /**
     * @param sender    サーバーと送信者を合わせた、数える単位の名前
     * @param nowMillis 今の時刻
     * @param amount    今回送った数
     * @return 今回の分を含めた、直近の時間内の合計
     */
    public synchronized int add(String sender, long nowMillis, int amount)
    {
        if(sentBySender.size() > CLEANUP_SIZE)
            removeExpired(nowMillis);
        Deque<Sent> sent = sentBySender.computeIfAbsent(sender, key -> new ArrayDeque<>());
        while(!sent.isEmpty() && sent.peekFirst().timeMillis() <= nowMillis - windowMillis)
            sent.removeFirst();
        sent.addLast(new Sent(nowMillis, amount));
        return sent.stream().mapToInt(Sent::amount).sum();
    }
    
    /**
     * 違反として処理したあとに呼ぶ。同じ連投の続きで、1通ごとに違反を重ねないようにする。
     */
    public synchronized void reset(String sender)
    {
        sentBySender.remove(sender);
    }
    
    private void removeExpired(long nowMillis)
    {
        Iterator<Deque<Sent>> all = sentBySender.values().iterator();
        while(all.hasNext())
        {
            Deque<Sent> sent = all.next();
            if(sent.isEmpty() || sent.peekLast().timeMillis() <= nowMillis - windowMillis)
                all.remove();
        }
    }
}
