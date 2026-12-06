package android.os;

public final class CancellationSignal {
    public interface OnCancelListener { void onCancel(); }
    private volatile boolean canceled;
    private OnCancelListener listener;

    public boolean isCanceled() { return canceled; }
    public void throwIfCanceled() { if (canceled) throw new OperationCanceledException(); }
    public synchronized void setOnCancelListener(OnCancelListener listener) {
        this.listener = listener;
        if (canceled && listener != null) listener.onCancel();
    }
    public void cancel() {
        OnCancelListener current;
        synchronized (this) { canceled = true; current = listener; }
        if (current != null) current.onCancel();
    }
}
