package tw.zhuyin.keyboard;

import java.util.ArrayList;

final class KeyboardLayout {
    static final class Row {
        final ArrayList<Key> keys = new ArrayList<>();
        float heightFactor = 1f;

        float units() {
            float u = 0;
            for (Key k : keys) u += k.units;
            return u;
        }
    }

    final String name;
    final float units;
    final ArrayList<Row> rows = new ArrayList<>();

    KeyboardLayout(String name, float units) {
        this.name = name;
        this.units = units;
    }

    Row row() {
        Row r = new Row();
        rows.add(r);
        return r;
    }

    Key find(int code) {
        for (Row r : rows) for (Key k : r.keys) if (k.code == code) return k;
        return null;
    }
}
