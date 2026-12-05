package com.photostudioai.editor
import android.app.Activity
import androidx.compose.runtime.*
import com.android.billingclient.api.*

class PremiumBilling(private val activity:Activity){
    data class Plan(val product:ProductDetails,val offer:ProductDetails.SubscriptionOfferDetails){
        val period get()=offer.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod?:""
        val price get()=offer.pricingPhases.pricingPhaseList.joinToString(" → "){it.formattedPrice+" / "+it.billingPeriod}
    }
    private val ids=listOf("photostudio_premium_monthly","photostudio_premium_yearly")
    var premium by mutableStateOf(false);private set
    var ready by mutableStateOf(false);private set
    var plans by mutableStateOf<List<Plan>>(emptyList());private set
    var status by mutableStateOf("connecting");private set
    private var connecting=false
    private var closed=false
    private val client=BillingClient.newBuilder(activity).setListener{r,p->
        if(r.responseCode==BillingClient.BillingResponseCode.OK&&p!=null){handle(p);refresh()}
        else if(r.responseCode==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)refresh()
        else if(r.responseCode!=BillingClient.BillingResponseCode.USER_CANCELED)status="unavailable"
    }.enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).enableAutoServiceReconnection().build()
    fun connect(){
        if(closed||connecting)return
        if(client.isReady){refresh();products();return}
        connecting=true
        client.startConnection(object:BillingClientStateListener{
            override fun onBillingSetupFinished(r:BillingResult){connecting=false;ready=r.responseCode==BillingClient.BillingResponseCode.OK;status=if(ready)"ready" else "unavailable";if(ready){refresh();products()}}
            override fun onBillingServiceDisconnected(){connecting=false;ready=false;status="disconnected"}
        })
    }
    private fun valid(p:Purchase)=p.purchaseState==Purchase.PurchaseState.PURCHASED&&p.products.any{it in ids}
    private fun handle(list:List<Purchase>){
        for(p in list)if(valid(p)&&!p.isAcknowledged)client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()){r->if(r.responseCode==BillingClient.BillingResponseCode.OK)refresh()}
        if(list.any{it.purchaseState==Purchase.PurchaseState.PENDING})status="pending"
    }
    fun refresh(){
        if(!client.isReady||closed)return
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()){r,list->
            if(r.responseCode==BillingClient.BillingResponseCode.OK){premium=list.any{valid(it)&&it.isAcknowledged};status=if(premium)"active" else "ready";handle(list)}
            else{premium=false;status="unavailable"}
        }
    }
    fun products(){
        if(!client.isReady||closed)return
        val list=ids.map{QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.SUBS).build()}
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build()){r,data->
            plans=if(r.responseCode==BillingClient.BillingResponseCode.OK)data.productDetailsList.flatMap{p->p.subscriptionOfferDetails.orEmpty().map{Plan(p,it)}}else emptyList()
        }
    }
    fun buy(plan:Plan){
        if(!client.isReady||premium)return
        val p=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(plan.product).setOfferToken(plan.offer.offerToken).build()
        if(client.launchBillingFlow(activity,BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(p)).build()).responseCode!=BillingClient.BillingResponseCode.OK)status="unavailable"
    }
    fun close(){closed=true;client.endConnection()}
}
