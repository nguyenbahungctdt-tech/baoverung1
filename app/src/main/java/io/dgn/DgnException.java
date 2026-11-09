package io.dgn;

import androidx.annotation.Keep;

@Keep
public class DgnException extends RuntimeException {
    public DgnException(String str) {
        super(str);
    }
    public DgnException(String str, Throwable cause) {
        super(str, cause);
    }
}
