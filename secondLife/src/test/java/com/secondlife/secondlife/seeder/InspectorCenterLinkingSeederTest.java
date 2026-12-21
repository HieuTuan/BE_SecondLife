package com.secondlife.secondlife.seeder;

import com.secondlife.secondlife.config.InspectionCenterSeedProperties;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.RoleCode;
import com.secondlife.secondlife.repository.PermissionRepository;
import com.secondlife.secondlife.repository.RoleRepository;
import com.secondlife.secondlife.repository.SellerVerificationRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.InspectionCenterProfileService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InspectorCenterLinkingSeederTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SellerVerificationRepository sellerVerificationRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private InspectionCenterProfileService profileService;

    @Test
    void rbacSeederAttachesExistingUnlinkedInspectorToHcmCenter() throws Exception {
        RbacDataSeeder seeder = new RbacDataSeeder(
                roleRepository, permissionRepository, userRepository, sellerVerificationRepository, passwordEncoder);
        ReflectionTestUtils.setField(seeder, "adminSeederEnabled", false);
        ReflectionTestUtils.setField(seeder, "sellerSeederEnabled", false);
        ReflectionTestUtils.setField(seeder, "buyerSeederEnabled", false);
        ReflectionTestUtils.setField(seeder, "staffSeederEnabled", false);
        ReflectionTestUtils.setField(seeder, "inspectionCenterSeederEnabled", true);
        ReflectionTestUtils.setField(seeder, "inspectionCenterEmail", "center@secondlife.com");
        ReflectionTestUtils.setField(seeder, "inspectionCenterPassword", "123456");
        ReflectionTestUtils.setField(seeder, "inspectionCenterFullName", "Trung_Tam_Kiem_Dinh_HCM");
        ReflectionTestUtils.setField(seeder, "inspectorSeederEnabled", true);
        ReflectionTestUtils.setField(seeder, "inspectorEmail", "inspector@secondlife.com");
        ReflectionTestUtils.setField(seeder, "inspectorPassword", "123456");
        ReflectionTestUtils.setField(seeder, "inspectorFullName", "Kiem_Dinh_Vien_HCM");

        when(permissionRepository.findByCode(any())).thenAnswer(inv -> Optional.empty());
        when(permissionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(roleRepository.findByCodeWithPermissions(any())).thenAnswer(inv ->
                Optional.of(new Role(inv.getArgument(0), inv.getArgument(0), "desc")));

        User hcmCenter = new User("center@secondlife.com", "hash", AccountStatus.ACTIVE);
        User unlinkedInspector = new User("inspector@secondlife.com", "hash", AccountStatus.ACTIVE);
        when(userRepository.existsByEmailIgnoreCase("center@secondlife.com")).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("center@secondlife.com")).thenReturn(Optional.of(hcmCenter));
        when(userRepository.findByEmailIgnoreCase("inspector@secondlife.com")).thenReturn(Optional.of(unlinkedInspector));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        seeder.run(new DefaultApplicationArguments());

        assertSame(hcmCenter, unlinkedInspector.getManager());
        verify(userRepository).save(unlinkedInspector);
    }

    @Test
    void center2SeederProvisionsAndAttachesInspector2ToHanoiCenter() {
        InspectionCenterSeedProperties props = new InspectionCenterSeedProperties(
                "center2@secondlife.com", "123456", "Trung_Tam_Kiem_Dinh_HN",
                "02400000000", "Thành phố Hà Nội", "Xã Hòa Lạc", "Khu CNC Hòa Lạc",
                new BigDecimal("21.0135277"), new BigDecimal("105.5252615"));
        InspectionCenterAccountSeeder seeder = new InspectionCenterAccountSeeder(
                props, roleRepository, userRepository, passwordEncoder, profileService);
        ReflectionTestUtils.setField(seeder, "inspector2Enabled", true);
        ReflectionTestUtils.setField(seeder, "inspector2Email", "inspector2@secondlife.com");
        ReflectionTestUtils.setField(seeder, "inspector2Password", "123456");
        ReflectionTestUtils.setField(seeder, "inspector2FullName", "Kiem_Dinh_Vien_HN");

        User center2 = new User("center2@secondlife.com", "hash", AccountStatus.ACTIVE);
        Role inspectorRole = new Role(RoleCode.INSPECTOR.name(), "Inspector", "desc");

        when(userRepository.findByEmailIgnoreCase("center2@secondlife.com")).thenReturn(Optional.of(center2));
        when(userRepository.findByEmailIgnoreCase("inspector2@secondlife.com")).thenReturn(Optional.empty());
        when(roleRepository.findByCode(RoleCode.INSPECTOR.name())).thenReturn(Optional.of(inspectorRole));
        when(passwordEncoder.encode("123456")).thenReturn("encoded");
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, atLeastOnce()).save(captor.capture());
        User savedInspector2 = captor.getValue();
        assertEquals("inspector2@secondlife.com", savedInspector2.getEmail());
        assertSame(center2, savedInspector2.getManager());
        assertEquals("Kiem_Dinh_Vien_HN", savedInspector2.getProfile().getFullName());
    }
}
