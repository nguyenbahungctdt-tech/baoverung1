package io.dgn;

import androidx.annotation.Keep;

@Keep
public class InvalidDgnException extends DgnException {
    public InvalidDgnException(String str) {
        super(str);
    }
}
