package com.example.inventory.catalog;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 预置唯一的主仓库，作为录单时的默认选项。
 * 本项目按规格只设一个主仓库、不做仓间调拨，因此不提供切换默认仓库的能力。
 */
@Component
public class WarehouseInitializer implements ApplicationRunner {

    private static final String MAIN_CODE = "MAIN";

    private final WarehouseMapper warehouseMapper;

    public WarehouseInitializer(WarehouseMapper warehouseMapper) {
        this.warehouseMapper = warehouseMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (warehouseMapper.countByCode(MAIN_CODE) > 0) {
            return;
        }
        Warehouse main = new Warehouse();
        main.setCode(MAIN_CODE);
        main.setName("主仓库");
        main.setLocation("");
        main.setIsDefault(1);
        warehouseMapper.insert(main);
    }
}
