package com.photostudioai.editor

import android.app.Activity
import android.os.SystemClock
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class TestAds(private val activity:Activity,private val allowed:()->Boolean) {
    private var interstitial:InterstitialAd?=null
    private var rewarded:RewardedAd?=null
    private var loadingI=false
    private var loadingR=false
    private var lastShown=SystemClock.elapsedRealtime()
    private var fullScreen=false
    fun load(){
        if(!BuildConfig.ADS_ENABLED||!allowed())return
        if(interstitial==null&&!loadingI){
            loadingI=true
            InterstitialAd.load(activity,BuildConfig.INTERSTITIAL_ID,AdRequest.Builder().build(),object:InterstitialAdLoadCallback(){
                override fun onAdLoaded(ad:InterstitialAd){loadingI=false;interstitial=ad}
                override fun onAdFailedToLoad(error:LoadAdError){loadingI=false}
            })
        }
        if(rewarded==null&&!loadingR){
            loadingR=true
            RewardedAd.load(activity,BuildConfig.REWARDED_ID,AdRequest.Builder().build(),object:RewardedAdLoadCallback(){
                override fun onAdLoaded(ad:RewardedAd){loadingR=false;rewarded=ad}
                override fun onAdFailedToLoad(error:LoadAdError){loadingR=false}
            })
        }
    }
    fun transition(){
        if(!allowed()||fullScreen||SystemClock.elapsedRealtime()-lastShown<180_000)return
        val ad=interstitial?:run{load();return}
        interstitial=null;fullScreen=true;lastShown=SystemClock.elapsedRealtime()
        ad.fullScreenContentCallback=object:FullScreenContentCallback(){
            override fun onAdDismissedFullScreenContent(){fullScreen=false;load()}
            override fun onAdFailedToShowFullScreenContent(error:AdError){fullScreen=false;load()}
        }
        ad.show(activity)
    }
    fun reward(onEarn:()->Unit,onUnavailable:()->Unit){
        if(!allowed()||fullScreen){onUnavailable();return}
        val ad=rewarded?:run{load();onUnavailable();return}
        rewarded=null;fullScreen=true;lastShown=SystemClock.elapsedRealtime()
        ad.fullScreenContentCallback=object:FullScreenContentCallback(){
            override fun onAdDismissedFullScreenContent(){fullScreen=false;load()}
            override fun onAdFailedToShowFullScreenContent(error:AdError){fullScreen=false;onUnavailable();load()}
        }
        ad.show(activity){onEarn()}
    }
}
