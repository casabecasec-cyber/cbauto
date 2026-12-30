package ec.becas.auto;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

/** Tras reiniciar el celular, vuelve a arrancar el motor en cuanto haya WiFi. */
public final class Reinicio extends JobService {
    private static final int JOB = 41;

    public static final class Aviso extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
            if (!Motor.supported() || !Motor.paired(c) || !Motor.alone(c)) return;
            NetworkRequest wifi = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    // sirve cualquier WiFi, con o sin internet
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED).build();
            c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(JOB,
                    new ComponentName(c, Reinicio.class)).setRequiredNetwork(wifi)
                    .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).build());
        }
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        Shell.init(this);
        new Thread(() -> jobFinished(p, !Motor.start(this) && Motor.paired(this)), "becasauto-reinicio").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
