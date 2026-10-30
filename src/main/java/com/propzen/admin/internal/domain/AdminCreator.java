package com.propzen.admin.internal.domain;

import com.propzen.admin.internal.persistence.AdminRepository;
import com.propzen.shared.phone.InvalidPhoneNumberException;
import com.propzen.shared.phone.PhoneNumber;
import com.propzen.shared.phone.PhoneNumbers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates admins. There is no admin sign-up: the first admin comes from the {@code --create-admin} command.
 */
@Service
public class AdminCreator {

    private final AdminRepository admins;
    private final PhoneNumbers phoneNumbers;

    public AdminCreator(AdminRepository admins, PhoneNumbers phoneNumbers) {
        this.admins = admins;
        this.phoneNumbers = phoneNumbers;
    }

    /**
     * Creates the very first admin; refuses once any admin exists, so the command can't be misused later.
     */
    @Transactional
    public Admin createFirst(String email, String name, String phone) {
        if (admins.count() > 0) {
            throw new IllegalStateException("An admin already exists. Further admins are added by an existing admin.");
        }
        return create(email, name, phone);
    }

    /**
     * Creates an admin without a password; they set it with an SMS code.
     *
     * @param phone an Indian mobile number, typed any way
     */
    @Transactional
    public Admin create(String email, String name, String phone) {
        if (email == null || !email.strip().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || email.length() > 254) {
            throw new IllegalArgumentException("Give a valid email address.");
        }
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Give a name of 1 to 100 characters.");
        }
        PhoneNumber number;
        try {
            number = phoneNumbers.normalise(phone, "IN");
        } catch (InvalidPhoneNumberException e) {
            throw new IllegalArgumentException("Give a valid Indian mobile number.");
        }
        if (!number.isIndian()) {
            throw new IllegalArgumentException("Admins need an Indian mobile number for now (SMS codes).");
        }
        if (admins.existsByEmail(email.strip())) {
            throw new IllegalArgumentException("An admin with this email already exists.");
        }
        if (admins.existsByPhone(number.international())) {
            throw new IllegalArgumentException("An admin with this mobile number already exists.");
        }
        return admins.save(Admin.create(email.strip(), name.strip().replaceAll("\\s+", " "), number.international()));
    }
}
