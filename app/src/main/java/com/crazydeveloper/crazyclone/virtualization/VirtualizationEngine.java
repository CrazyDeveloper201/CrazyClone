package com.crazydeveloper.crazyclone.virtualization;

import android.content.Context;
import com.crazydeveloper.crazyclone.models.CloneInfo;

/** Methods block, so call them off the main thread. A null result means success. */
public interface VirtualizationEngine {
    String launch(Context context, CloneInfo clone);

    String stop(CloneInfo clone);

    String clearData(CloneInfo clone);

    String addGoogleServices(Context context, CloneInfo clone);

    void remove(CloneInfo clone);
}
