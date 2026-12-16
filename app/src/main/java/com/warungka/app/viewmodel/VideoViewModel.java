package com.warungka.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.warungka.app.model.VideoReel;

import java.util.Collections;
import java.util.List;

/**
 * ViewModel for Video Reels screen (no dummy data; starts in clean EMPTY state until API data arrives).
 */
public class VideoViewModel extends ViewModel {

    public enum UiState {
        LOADING,
        EMPTY,
        CONTENT,
        ERROR
    }

    private final MutableLiveData<UiState> uiState = new MutableLiveData<>(UiState.EMPTY);
    private final MutableLiveData<List<VideoReel>> reels = new MutableLiveData<>(Collections.emptyList());

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public LiveData<List<VideoReel>> getReels() {
        return reels;
    }

    public void setReelsFromServer(List<VideoReel> serverReels) {
        if (serverReels == null || serverReels.isEmpty()) {
            reels.setValue(Collections.emptyList());
            uiState.setValue(UiState.EMPTY);
        } else {
            reels.setValue(serverReels);
            uiState.setValue(UiState.CONTENT);
        }
    }

    public void refreshVideos() {
        uiState.setValue(UiState.LOADING);
        // Hook for real API / repository call; currently resolves cleanly to EMPTY without dummy data
        List<VideoReel> current = reels.getValue();
        if (current == null || current.isEmpty()) {
            uiState.setValue(UiState.EMPTY);
        } else {
            uiState.setValue(UiState.CONTENT);
        }
    }
}
