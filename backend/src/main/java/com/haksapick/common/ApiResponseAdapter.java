package com.haksapick.common;

import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


/** Integration seam: the platform supplies the approved CommonResponse implementation. */
public interface ApiResponseAdapter {
    Object success(Object data);
    Object error(String code, String message);
}
