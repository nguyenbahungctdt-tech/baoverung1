package io.dgn;

import androidx.annotation.Keep;

@Keep
public class UnsupportedDgnException extends DgnException {
    public UnsupportedDgnException(String str) {
        super(str);
    }
}
