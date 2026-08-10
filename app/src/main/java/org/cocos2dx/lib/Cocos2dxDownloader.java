package org.cocos2dx.lib;

import android.content.Context;

public class Cocos2dxDownloader {

    public int _id;

    public Cocos2dxDownloader(Context context, int id) {
        this._id = id;
    }

    public Cocos2dxDownloader(Context context) {
        this._id = 0;
    }

    public void onProgress(
            int id,
            int taskId,
            int errorCode,
            long downloadedBytes,
            long totalBytes
    ){
    }

    public void onFinish(
            int id,
            int taskId,
            int errorCode,
            String errorMessage,
            byte[] data
    ){
    }

    public void cancel(int taskId){
    }

    public void destroy(){
    }
}
