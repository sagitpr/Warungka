package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.Store;

import java.util.List;

/**
 * Domain repository for Shops / Galleries (mirroring public.shops & public.shop_members).
 */
public class ShopRepository {

    private final WarungKaRepository delegate;

    public ShopRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public List<Store> getAllActiveShops() {
        return delegate.getAllStores();
    }

    public Store getShopById(String shopId) {
        return delegate.getStoreById(shopId);
    }

    public List<Store> getShopsForMember(String userEmail) {
        return delegate.getStoresForMember(userEmail);
    }

    public boolean isUserMemberOfShop(String shopId, String userEmail) {
        return delegate.isUserMemberOfStore(shopId, userEmail);
    }

    public void setShopOpenStatus(String shopId, boolean isOpen) {
        delegate.setStoreOpenStatus(shopId, isOpen);
    }

    public void updateShopFullProfile(String shopId, String name, String category, String description,
                                      String address, double lat, double lng,
                                      String openHours, double deliveryRadiusKm,
                                      double baseShippingIdr, double freeShippingMinIdr,
                                      boolean allowPickup, boolean allowDelivery,
                                      boolean isOpen, String avatarUri, String bannerUri) {
        delegate.updateStoreFullProfile(shopId, name, category, description, address, lat, lng,
                openHours, deliveryRadiusKm, baseShippingIdr, freeShippingMinIdr,
                allowPickup, allowDelivery, isOpen, avatarUri, bannerUri);
    }
}
