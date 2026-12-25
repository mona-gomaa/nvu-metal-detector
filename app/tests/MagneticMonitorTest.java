import edu.nvu.metallauncher.MagneticMonitor;
public class MagneticMonitorTest {
    static void check(boolean good, String desc) { if(!good) throw new AssertionError(desc); }
    static long feed(MagneticMonitor m, long t, double magnitude, int n) {
        for(int i=0;i<n;i++) {m.sample(0,magnitude,0,t); t+=100;}
        return t;
    }
    public static void main(String[] args) {
        MagneticMonitor m=new MagneticMonitor();
        long t=feed(m,0,50,25);
        check(m.isCalibrated(),"auto calibration"); check(!m.isAlert(),"quiet");
        check(m.threshold()==5,"quiet sensor sensitivity");
        t=feed(m,t,62,10); check(m.isAlert(),"sustained increase");
        double baseline=m.baseline(); t=feed(m,t,62,65);
        check(m.isAlert()&&m.baseline()==baseline,"alarm cannot learn target as baseline");
        t=feed(m,t,50,16); check(!m.isAlert(),"auto clear after removal");
        t=feed(m,t,37,12); check(m.isAlert(),"negative disturbance");
        t=feed(m,t,50,16);
        check(!m.isAlert(),"return to baseline");
        m.reset(); for(int i=0;i<25;i++)m.sample(0,i%2==0?48:53,0,i*100);
        check(m.isCalibrated()&&m.threshold()>5,"adaptive noise threshold");
        m.reset(); for(int i=0;i<25;i++)m.sample(0,i%2==0?48:70,0,i*100);
        check(!m.isCalibrated(),"unstable ambient calibration rejected");
        check(!m.sample(Double.NaN,0,0,3000),"invalid readings rejected");
        m.reset(); t=feed(m,0,50,25);
        t=feed(m,t,90,1); t=feed(m,t,50,15); check(!m.isAlert(),"short spikes do not raise persistent alarm");
        t=feed(m,t,62,10); check(m.isAlert(),"alert before lost data");
        m.sample(0,62,0,t+3000);
        check(!m.isCalibrated()&&!m.isAlert(),"stale data triggers clean calibration");
        System.out.println("PASS: automatic calibration, noise-based sensitivity, sustained positive and negative deviations, release, invalid and unstable input, no baseline drift during alert, spike suppression, stale-data recovery.");
    }
}
