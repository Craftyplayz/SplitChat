package dev.splitchat.chat;

import dev.splitchat.core.filter.IncomingMessage;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/** The last 50 received messages (any Route), for "test against recent chat" and "create rule from message". */
public final class RecentMessages {
    public static final int SIZE = 50;

    private record Recent(Component message, IncomingMessage normalized) {}

    // Guarded by itself: written on the client thread, read by the Rule editor's web thread.
    private static final Deque<Recent> RECENT = new ArrayDeque<>(SIZE);

    private RecentMessages() {}

    /** Client thread. */
    public static void record(Component message, IncomingMessage normalized) {
        synchronized (RECENT) {
            if (RECENT.size() == SIZE) RECENT.removeFirst();
            RECENT.addLast(new Recent(message, normalized));
        }
    }

    /** Oldest first. Safe from any thread (returns a copy). */
    public static List<IncomingMessage> list() {
        synchronized (RECENT) {
            List<IncomingMessage> out = new ArrayList<>(RECENT.size());
            for (Recent r : RECENT) out.add(r.normalized);
            return out;
        }
    }

    /** The normalized form of a recently received component (same instance or equal content), or null. */
    public static IncomingMessage find(Component message) {
        synchronized (RECENT) {
            IncomingMessage equal = null;
            for (Iterator<Recent> it = RECENT.descendingIterator(); it.hasNext(); ) {
                Recent r = it.next();
                if (r.message == message) return r.normalized;
                if (equal == null && r.message.equals(message)) equal = r.normalized;
            }
            return equal;
        }
    }
}
