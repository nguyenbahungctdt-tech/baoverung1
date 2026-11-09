package io.dgn;

import androidx.annotation.Keep;

@Keep
public class DgnLimitException extends DgnException {
    public DgnLimitException(String str) {
        super(str);
    }
}
