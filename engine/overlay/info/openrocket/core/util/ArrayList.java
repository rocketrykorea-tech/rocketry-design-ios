// SPDX-License-Identifier: GPL-3.0-or-later
package info.openrocket.core.util;

import java.util.Collection;

/** OpenRocket's ArrayList; TeaVM's ArrayList.clone() does not keep the subclass, so this copies itself. */
public class ArrayList<E> extends java.util.ArrayList<E> {
    public ArrayList() {}

    public ArrayList(Collection<? extends E> c) { super(c); }

    public ArrayList(int initialCapacity) { super(initialCapacity); }

    @Override public ArrayList<E> clone() { return new ArrayList<>(this); }
}
