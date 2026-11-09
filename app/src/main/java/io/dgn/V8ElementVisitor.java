package io.dgn;

import androidx.annotation.Keep;

@Keep
public interface V8ElementVisitor {
    @Keep
    boolean onElement(String elementJson);

    @Keep
    void onModelEnd();

    @Keep
    boolean onModelStart(String modelJson);
}
