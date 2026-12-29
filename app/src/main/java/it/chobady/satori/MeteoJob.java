package it.chobady.satori;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Il meteo per l'orologio, ogni mezz'ora circa anche se il telefono resta in tasca. */
public class MeteoJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try { Polso.aggiornaMeteo(getApplicationContext()); } catch (Exception ignored) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
