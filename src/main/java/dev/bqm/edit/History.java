package dev.bqm.edit;

import static dev.bqm.edit.Graph.require;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

/** Server thread only. Moving the cursor happens after a successful save. */
final class History {

    private final Deque<BookData> undo = new ArrayDeque<>();
    private final Deque<BookData> redo = new ArrayDeque<>();
    private UUID author;
    private BookData head;

    void clear() {
        undo.clear();
        redo.clear();
        author = null;
        head = null;
    }

    boolean current(BookData before) {
        return head == null || head.matches(before);
    }

    BookData target(UUID user, Operation op) {
        Deque<BookData> stack = op == Operation.UNDO ? undo : redo;
        require(user.equals(author) && !stack.isEmpty(), "history");
        return stack.getFirst();
    }

    void commit(UUID user, Operation op, BookData before, BookData after) {
        if (!user.equals(author)) {
            clear();
        }
        if (op == Operation.UNDO) {
            undo.pop();
            redo.push(before);
        } else {
            if (op == Operation.REDO) {
                redo.pop();
            } else {
                redo.clear();
            }
            undo.push(before);
            if (undo.size() > 12) {
                undo.removeLast();
            }
        }
        head = after;
        author = user;
    }
}
