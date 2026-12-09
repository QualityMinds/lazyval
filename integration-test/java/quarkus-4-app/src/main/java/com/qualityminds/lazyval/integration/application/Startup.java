package com.qualityminds.lazyval.integration.application;

import com.qualityminds.lazyval.integration.domain.Order;
import com.qualityminds.lazyval.integration.domain.OrderRepository;
import com.qualityminds.lazyval.integration.shared.CouponCode;
import com.qualityminds.lazyval.integration.shared.EMail;
import com.qualityminds.lazyval.integration.shared.Isbn;
import com.qualityminds.lazyval.integration.shared.Quantity;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.common.annotation.Identifier;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Currency;

@ApplicationScoped
public class Startup {

    private final OrderRepository jpaRepository;
    // private final OrderRepository cassandraRepository;
    private final OrderRepository mongoRepository;
    private final OrderRepository redisRepository;

    public static final Order DefaultOrderA = Order.create(
            Isbn.parse("3-86680-192-0"),
            new Quantity(1),
            new EMail("a@b.de"),
            Currency.getInstance("EUR"),
            null);
    public static final Order DefaultOrderB = Order.create(
            Isbn.parse("978-3-86680-192-9"),
            new Quantity(1),
            new EMail("x@y.de"),
            Currency.getInstance("USD"),
            CouponCode.ofNullable("FRESH12"));

    @Inject
    public Startup(
            @Identifier("jpa") OrderRepository jpaRepository,
            // @Identifier("cassandra") OrderRepository cassandraRepository,
            @Identifier("mongo") OrderRepository mongoRepository,
            @Identifier("redis") OrderRepository redisRepository)
    {
        this.jpaRepository = jpaRepository;
        // this.cassandraRepository = cassandraRepository;
        this.mongoRepository = mongoRepository;
        this.redisRepository = redisRepository;
    }

    @Transactional
    void onStart(@Observes StartupEvent ev) {
        // push demo entities to all storages
        if(jpaRepository.findAll().isEmpty()) {
            jpaRepository.save(DefaultOrderA);
            jpaRepository.save(DefaultOrderB);
        }
        // if(cassandraRepository.findAll().isEmpty()) {
        //     cassandraRepository.save(DefaultOrderA);
        //     cassandraRepository.save(DefaultOrderB);
        // }
        if(mongoRepository.findAll().isEmpty()) {
            mongoRepository.save(DefaultOrderA);
            mongoRepository.save(DefaultOrderB);
        }
        if(redisRepository.findAll().isEmpty()) {
            redisRepository.save(DefaultOrderA);
            redisRepository.save(DefaultOrderB);
        }
    }
}
