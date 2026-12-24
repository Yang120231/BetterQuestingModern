package dev.bqm.client;

final class Theme {

    final int background = 0xff3c424c, panel = 0xff2d3137, inset = 0xff23272d;
    final int text = 0xfff5f5f5, muted = 0xffbababd, accent = 0xff63feff, border = 0xff161a1e;
    final int locked = 0xff979592, available = 0xffdfdfdf, active = 0xff1cebea;
    final int pending = 0xffffc252, complete = 0xff57ff57, repeat = 0xffc594ff;
    final int incoming = 0xff10c8cd, outgoing = 0xffd1d015;
    final int blueprint = 0xff5aabff, blueprintHover = 0xffb0e3ff;
    final Shape shape = Shape.ROUND;
    Path line = Path.STRAIGHT;

    enum Path {
        STRAIGHT,
        ELBOW,
        CURVE
    }

    int color(QuestModel.State state) {
        switch (state) {
            case LOCKED:
                return locked;
            case ACTIVE:
                return active;
            case PENDING:
                return pending;
            case COMPLETE:
            case CLAIMED:
                return complete;
            case REPEAT:
                return repeat;
            default:
                return available;
        }
    }
}
