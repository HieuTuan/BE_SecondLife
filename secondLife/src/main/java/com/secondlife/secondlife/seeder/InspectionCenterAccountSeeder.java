package com.secondlife.secondlife.seeder;

import com.secondlife.secondlife.config.InspectionCenterSeedProperties;
import com.secondlife.secondlife.dto.request.InspectionCenterProfileRequest;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserProfile;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.RoleCode;
import com.secondlife.secondlife.repository.RoleRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.InspectionCenterProfileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
@EnableConfigurationProperties(InspectionCenterSeedProperties.class)
@ConditionalOnProperty(name = "app.seeder.inspection-center-2.enabled", havingValue = "true")
public class InspectionCenterAccountSeeder implements ApplicationRunner {
    private final InspectionCenterSeedProperties settings;
    private final RoleRepository roles;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final InspectionCenterProfileService profiles;

    @Value("${app.seeder.inspector-2.enabled:false}")
    private boolean inspector2Enabled;

    @Value("${app.seeder.inspector-2.email:}")
    private String inspector2Email;

    @Value("${app.seeder.inspector-2.password:}")
    private String inspector2Password;

    @Value("${app.seeder.inspector-2.full-name:}")
    private String inspector2FullName;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(settings.email())) {
            throw new IllegalStateException("SEED_INSPECTION_CENTER_2_EMAIL is required");
        }

        String email = settings.email().strip().toLowerCase(Locale.ROOT);
        User center2 = users.findByEmailIgnoreCase(email).orElseGet(() -> createCenter2(email));
        seedLinkedInspector2(center2);
    }

    private User createCenter2(String email) {
        if (!StringUtils.hasText(settings.password())) {
            throw new IllegalStateException("SEED_INSPECTION_CENTER_2_PASSWORD is required");
        }

        Role centerRole = roles.findByCode(RoleCode.INSPECTION_CENTER.name())
                .orElseThrow(() -> new IllegalStateException("INSPECTION_CENTER role is not initialized"));
        User center = new User(email, passwordEncoder.encode(settings.password()), AccountStatus.ACTIVE);
        center.setEmailVerified(true);
        center.addRole(centerRole);
        users.save(center);
        profiles.updateMyProfile(center.getId(), new InspectionCenterProfileRequest(
                settings.fullName(), settings.phone(), settings.province(), null, settings.ward(),
                settings.streetAddress(), settings.latitude(), settings.longitude()));
        log.info("Provisioned inspection center seed account [{}]", email);
        return center;
    }

    private void seedLinkedInspector2(User center2) {
        if (!inspector2Enabled || !StringUtils.hasText(inspector2Email)) {
            return;
        }
        String normalizedEmail = inspector2Email.strip().toLowerCase(Locale.ROOT);
        var existingOpt = users.findByEmailIgnoreCase(normalizedEmail);
        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (existing.getManager() == null) {
                existing.setManager(center2);
                users.save(existing);
                log.info("Attached existing Inspector seed account [{}] to center [{}]",
                        normalizedEmail, center2.getEmail());
            }
            return;
        }

        if (!StringUtils.hasText(inspector2Password) || !StringUtils.hasText(inspector2FullName)) {
            throw new IllegalStateException("SEED_INSPECTOR_2_PASSWORD and SEED_INSPECTOR_2_FULL_NAME are required");
        }
        Role inspectorRole = roles.findByCode(RoleCode.INSPECTOR.name())
                .orElseThrow(() -> new IllegalStateException("INSPECTOR role is not initialized"));

        User inspector2 = new User(normalizedEmail, passwordEncoder.encode(inspector2Password), AccountStatus.ACTIVE);
        inspector2.setEmailVerified(true);
        inspector2.setProfile(new UserProfile(inspector2, inspector2FullName.strip(), null, null));
        inspector2.addRole(inspectorRole);
        inspector2.setManager(center2);
        users.save(inspector2);
        log.info("Provisioned inspector seed account [{}] attached to center [{}]",
                normalizedEmail, center2.getEmail());
    }
}
