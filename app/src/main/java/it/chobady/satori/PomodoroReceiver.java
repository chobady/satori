package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fine del pomodoro (sveglia di sistema). */
public class PomodoroReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Pomodoro.ACTION_END.equals(i.getAction())) Pomodoro.finish(c, true);
    }
}
