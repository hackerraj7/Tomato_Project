package com.tomato.customer.service;

import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.customer.domain.CustomerAddress;
import com.tomato.customer.dto.AddressDtos.AddressDto;
import com.tomato.customer.dto.AddressDtos.AddressUpsertRequest;
import com.tomato.customer.repository.CustomerAddressRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CustomerAddressService {

    private final CustomerAddressRepository addressRepository;

    public CustomerAddressService(CustomerAddressRepository addressRepository) {
        this.addressRepository = addressRepository;
    }

    @Transactional(readOnly = true)
    public List<AddressDto> listMyAddresses(UUID customerId) {
        return addressRepository.findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customerId)
                .stream()
                .map(AddressDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AddressDto getMyAddress(UUID customerId, UUID addressId) {
        CustomerAddress address = addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));
        return AddressDto.from(address);
    }

    @Transactional
    public AddressDto createAddress(UUID customerId, AddressUpsertRequest req) {
        boolean isFirst = addressRepository.countByCustomerId(customerId) == 0;
        boolean makeDefault = isFirst || Boolean.TRUE.equals(req.isDefault());

        if (makeDefault) {
            addressRepository.clearDefaultForCustomer(customerId);
        }

        CustomerAddress address = new CustomerAddress(customerId);
        applyFields(address, req);
        address.setDefault(makeDefault);
        return AddressDto.from(addressRepository.save(address));
    }

    @Transactional
    public AddressDto updateAddress(UUID customerId, UUID addressId, AddressUpsertRequest req) {
        CustomerAddress address = addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));

        if (Boolean.TRUE.equals(req.isDefault()) && !address.isDefault()) {
            addressRepository.clearDefaultForCustomer(customerId);
            address = addressRepository.findByIdAndCustomerId(addressId, customerId)
                    .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));
            address.setDefault(true);
        }

        applyFields(address, req);
        return AddressDto.from(addressRepository.save(address));
    }

    @Transactional
    public AddressDto setDefaultAddress(UUID customerId, UUID addressId) {
        addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));

        addressRepository.clearDefaultForCustomer(customerId);
        CustomerAddress reloaded = addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));
        reloaded.setDefault(true);
        return AddressDto.from(addressRepository.save(reloaded));
    }

    @Transactional
    public void deleteAddress(UUID customerId, UUID addressId) {
        CustomerAddress address = addressRepository.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Address", addressId));
        boolean wasDefault = address.isDefault();
        addressRepository.delete(address);
        addressRepository.flush();

        if (wasDefault) {
            List<CustomerAddress> remaining = addressRepository
                    .findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customerId);
            if (!remaining.isEmpty()) {
                CustomerAddress nextDefault = remaining.getFirst();
                nextDefault.setDefault(true);
                addressRepository.save(nextDefault);
            }
        }
    }

    private void applyFields(CustomerAddress a, AddressUpsertRequest req) {
        a.setAddressLabel(req.addressLabel());
        a.setRecipientName(req.recipientName().trim());
        a.setPhoneNumber(req.phoneNumber().trim());
        a.setAddressLine(req.addressLine().trim());
        a.setLandmark(trimOrNull(req.landmark()));
        a.setCity(req.city().trim());
        a.setState(req.state().trim());
        a.setPostalCode(req.postalCode().trim());
        a.setCountry(req.country() != null && !req.country().isBlank() ? req.country().trim() : "India");
        a.setLatitude(req.latitude());
        a.setLongitude(req.longitude());
        a.setDeliveryInstructions(trimOrNull(req.deliveryInstructions()));
    }

    private String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
