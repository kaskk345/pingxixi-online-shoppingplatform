package com.mall.service;

import com.mall.common.BizException;
import com.mall.dto.AddressView;
import com.mall.entity.Customer;
import com.mall.entity.CustomerAddress;
import com.mall.repository.CustomerAddressRepository;
import com.mall.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 收货地址管理：一个客户可维护多个地址，其中一个为默认地址；
 * 默认地址会同步到客户档案的 defaultAddress，兼容旧下单入口。
 */
@Service
@RequiredArgsConstructor
public class AddressService {

    /** 单客户地址数量上限 */
    private static final int MAX_ADDRESS = 10;

    private final CustomerAddressRepository addressRepository;
    private final CustomerRepository customerRepository;

    public List<AddressView> list(Long customerId) {
        return addressRepository.findByCustomerIdOrderByDefaultFlagDescCreatedAtDesc(customerId).stream()
                .map(this::toView)
                .toList();
    }

    /** 默认地址（下单时默认选中）；没有地址时返回 null */
    public AddressView getDefault(Long customerId) {
        return addressRepository.findFirstByCustomerIdAndDefaultFlagTrue(customerId)
                .map(this::toView)
                .orElseGet(() -> addressRepository
                        .findByCustomerIdOrderByDefaultFlagDescCreatedAtDesc(customerId).stream()
                        .findFirst().map(this::toView).orElse(null));
    }

    public CustomerAddress require(Long customerId, Long addressId) {
        return addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new BizException("收货地址不存在"));
    }

    @Transactional
    public AddressView create(Long customerId, String receiverName, String phone, String address,
                              String tag, Boolean defaultFlag) {
        if (addressRepository.countByCustomerId(customerId) >= MAX_ADDRESS) {
            throw new BizException("最多可保存 " + MAX_ADDRESS + " 个收货地址");
        }
        boolean first = addressRepository.countByCustomerId(customerId) == 0;
        boolean isDefault = first || Boolean.TRUE.equals(defaultFlag);
        if (isDefault) {
            clearDefault(customerId);
        }
        CustomerAddress saved = addressRepository.save(CustomerAddress.builder()
                .customerId(customerId)
                .receiverName(receiverName.trim())
                .phone(phone.trim())
                .address(address.trim())
                .tag(tag)
                .defaultFlag(isDefault)
                .build());
        if (isDefault) {
            syncToCustomer(customerId, saved);
        }
        return toView(saved);
    }

    @Transactional
    public AddressView update(Long customerId, Long addressId, String receiverName, String phone,
                              String address, String tag, Boolean defaultFlag) {
        CustomerAddress entity = require(customerId, addressId);
        entity.setReceiverName(receiverName.trim());
        entity.setPhone(phone.trim());
        entity.setAddress(address.trim());
        entity.setTag(tag);
        if (Boolean.TRUE.equals(defaultFlag)) {
            clearDefault(customerId);
            entity.setDefaultFlag(true);
        }
        addressRepository.save(entity);
        if (Boolean.TRUE.equals(entity.getDefaultFlag())) {
            syncToCustomer(customerId, entity);
        }
        return toView(entity);
    }

    @Transactional
    public void delete(Long customerId, Long addressId) {
        CustomerAddress entity = require(customerId, addressId);
        boolean wasDefault = Boolean.TRUE.equals(entity.getDefaultFlag());
        addressRepository.delete(entity);
        if (wasDefault) {
            addressRepository.findByCustomerIdOrderByDefaultFlagDescCreatedAtDesc(customerId).stream()
                    .findFirst()
                    .ifPresent(next -> {
                        next.setDefaultFlag(true);
                        addressRepository.save(next);
                        syncToCustomer(customerId, next);
                    });
        }
    }

    @Transactional
    public AddressView setDefault(Long customerId, Long addressId) {
        CustomerAddress entity = require(customerId, addressId);
        clearDefault(customerId);
        entity.setDefaultFlag(true);
        addressRepository.save(entity);
        syncToCustomer(customerId, entity);
        return toView(entity);
    }

    private void clearDefault(Long customerId) {
        List<CustomerAddress> list = addressRepository.findByCustomerIdOrderByDefaultFlagDescCreatedAtDesc(customerId);
        for (CustomerAddress item : list) {
            if (Boolean.TRUE.equals(item.getDefaultFlag())) {
                item.setDefaultFlag(false);
                addressRepository.save(item);
            }
        }
    }

    private void syncToCustomer(Long customerId, CustomerAddress address) {
        customerRepository.findById(customerId).ifPresent((Customer c) -> {
            c.setDefaultAddress(address.getAddress());
            customerRepository.save(c);
        });
    }

    private AddressView toView(CustomerAddress a) {
        return new AddressView(a.getId(), a.getReceiverName(), a.getPhone(), a.getAddress(),
                a.getTag(), Boolean.TRUE.equals(a.getDefaultFlag()));
    }
}
