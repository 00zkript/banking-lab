package com.banking.lab05;

import com.banking.shared.ApiException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.JacksonException;

@ApplicationScoped
public class ReportService {
    private final EntityManager entityManager;
    private final JsonMapper json;

    public ReportService(EntityManager entityManager, JsonMapper json) { this.entityManager = entityManager; this.json = json; }

    public ReportRun report(String strategy, int size) {
        if (size != 0 && size != 1000 && size != 10000 && size != 100000) throw new ApiException(400, "Unsupported fixture size");
        ReportStrategy selected;
        try { selected = ReportStrategy.valueOf(strategy); }
        catch (IllegalArgumentException exception) { throw new ApiException(400, "Unknown strategy"); }
        long start = System.nanoTime();
        ReportResult result = switch (selected) {
            case FOR -> Reports.imperative(ReportFixture.generate(size));
            case STREAM -> Reports.streams(ReportFixture.generate(size));
            case SQL -> sql(size);
        };
        return new ReportRun(selected, size, System.nanoTime() - start, result);
    }

    private ReportResult sql(int size) {
        String result = (String) entityManager.createNativeQuery(SQL).setParameter("size", size)
                .setHint("jakarta.persistence.query.timeout", 10000).getSingleResult();
        try { return json.readValue(result, ReportResult.class); }
        catch (JacksonException exception) { throw new IllegalStateException("Invalid SQL report", exception); }
    }

    private static final String SQL = """
            WITH raw AS (SELECT generate_series(0,CAST(:size AS integer)-1) AS n),
            unique_sales AS (SELECT DISTINCT CASE WHEN n%100=99 THEN n-1 ELSE n END AS i FROM raw),
            sales AS (SELECT i, 'client-'||lpad((i%100)::text,3,'0') AS client,
                DATE '2026-01-01' + (i%30)::integer AS day,
                ((i%1000+100)::numeric/100)*(i%3+1)+5.00 AS total FROM unique_sales),
            detail_rows AS (
                SELECT i, (ARRAY['ELECTRONICS','OFFICE','FOOD'])[i%3+1] AS category,
                    ((i%1000+100)::numeric/100)*(i%3+1) AS total FROM unique_sales
                UNION ALL
                SELECT i, (ARRAY['ELECTRONICS','OFFICE','FOOD'])[(i+1)%3+1],5.00 FROM unique_sales),
            clients AS (SELECT client,round(sum(total),2) AS total FROM sales GROUP BY client),
            categories AS (SELECT category,round(sum(total),2) AS total FROM detail_rows GROUP BY category),
            days AS (SELECT day,round(sum(total),2) AS total FROM sales GROUP BY day),
            top AS (SELECT * FROM clients ORDER BY total DESC,client LIMIT 10)
            SELECT jsonb_build_object(
                'rawSales',:size, 'uniqueSales',(SELECT count(*) FROM sales),
                'duplicates',:size-(SELECT count(*) FROM sales),
                'total',coalesce((SELECT round(sum(total),2) FROM sales),0.00),
                'average',coalesce((SELECT round(avg(total),2) FROM sales),0.00),
                'clients',coalesce((SELECT jsonb_object_agg(client,total) FROM clients),'{}'::jsonb),
                'categories',coalesce((SELECT jsonb_object_agg(category,total) FROM categories),'{}'::jsonb),
                'dates',coalesce((SELECT jsonb_object_agg(day::text,total) FROM days),'{}'::jsonb),
                'top10',coalesce((SELECT jsonb_agg(jsonb_build_object('client',client,'total',total)
                    ORDER BY total DESC,client) FROM top),'[]'::jsonb),
                'details',(SELECT count(*) FROM detail_rows),
                'expensive',(SELECT count(*) FROM sales WHERE total>=20),
                'cheap',(SELECT count(*) FROM sales WHERE total<20),
                'hasFood',EXISTS(SELECT 1 FROM detail_rows WHERE category='FOOD'),
                'firstOffice',(SELECT min(i)+1 FROM detail_rows WHERE category='OFFICE')
            )::text
            """;
}
