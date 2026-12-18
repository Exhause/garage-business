package ru.rsatu.services;

import jakarta.ws.rs.NotFoundException;
import ru.rsatu.dto.BoxDto;
import ru.rsatu.dto.BrandDto;
import ru.rsatu.dto.OccupiedBoxDto;
import ru.rsatu.dto.BoxFullDto;
import ru.rsatu.dto.RentInfoDto;
import ru.rsatu.entities.*;

import jakarta.transaction.Transactional;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class BoxService {

    @Transactional
    public void addBox() {
        Box box = new Box();
        box.persist();
    }

    @Transactional
    public void deleteBox(Long boxId) {
        Box box = Box.findById(boxId);
        if (box == null) throw new NotFoundException("Бокс не найден");
        // проверяем, что бокс пуст
        BoxStorageCar rent = BoxStorageCar.find("box", box).firstResult();
        if (rent != null) throw new IllegalStateException("Бокс занят, нельзя закрыть");
        box.delete();
    }

    public List<BoxDto> getAllBoxes() {
        return Box.getEntityManager().createQuery(
                "SELECT NEW ru.rsatu.dto.BoxDto(b.id, " +
                        "NOT EXISTS (SELECT 1 FROM BoxStorageCar bsc WHERE bsc.box.id = b.id)) " +
                        "FROM Box b", BoxDto.class
        ).getResultList();
    }

    public BoxFullDto getBoxById(Long id) {
        boolean isFree = Box.getEntityManager().createQuery(
                "SELECT NOT EXISTS (SELECT 1 FROM BoxStorageCar bsc WHERE bsc.box.id = :boxId)",
                Boolean.class
        ).setParameter("boxId", id).getSingleResult();

        BoxFullDto dto = new BoxFullDto(isFree);

        if (!isFree) {
            dto.rentInfo = Box.getEntityManager().createQuery(
                    "SELECT NEW ru.rsatu.dto.RentInfoDto(cl.lastName, cl.firstName, cl.middleName, cl.address, " +
                            "c.id, b.name, bsc.receiptNumber, bsc.startDate, bsc.endDate, bsc.pricePerDay) " +
                            "FROM BoxStorageCar bsc " +
                            "JOIN bsc.car c " +
                            "JOIN c.client cl " +
                            "JOIN c.brand b " +
                            "WHERE bsc.box.id = :boxId",
                    RentInfoDto.class
            ).setParameter("boxId", id).getSingleResult();
        }

        dto.allowedBrands = Box.getEntityManager().createQuery(
                "SELECT NEW ru.rsatu.dto.BrandDto(b.id, b.name) " +
                        "FROM BoxSpecializationBrand bsb " +
                        "JOIN bsb.brand b " +
                        "WHERE bsb.id.boxId = :boxId",
                BrandDto.class
        ).setParameter("boxId", id).getResultList();

        return dto;
    }

    @Transactional
    public List<Long> getFreeBoxes() {
        return Box.getEntityManager().createQuery(
                "SELECT b.id FROM Box b WHERE b.id NOT IN " +
                        "(SELECT bsc.box.id FROM BoxStorageCar bsc)", Long.class
        ).getResultList();
    }

    @Transactional
    public List<Long> getSpecializedOnCar(Long carId) {
        Car car = Car.findById(carId);
        return Box.getEntityManager()
                .createQuery(
                        "SELECT bsb.box.id FROM BoxSpecializationBrand bsb " +
                                "WHERE bsb.brand.id = :brandId " +
                                "AND bsb.box NOT IN (SELECT bsc.box from BoxStorageCar bsc)",
                        Long.class)
                .setParameter("brandId", car.brand.id)
                .getResultList();
    }

    @Transactional
    public List<BrandDto> getAvailableBrands(Long boxId) {
        return Box.getEntityManager()
                .createQuery(
                        "SELECT NEW ru.rsatu.dto.BrandDto(br.id, br.name) " +
                                "FROM BoxSpecializationBrand bsb JOIN bsb.brand br WHERE bsb.box.id = :boxId",
                        BrandDto.class)
                .setParameter("boxId", boxId)
                .getResultList();
    }

    @Transactional
    public List<OccupiedBoxDto> getOccupiedWithPrices() {
        return Box.getEntityManager()
                .createQuery(
                        "SELECT NEW ru.rsatu.dto.OccupiedBoxDto(bsc.box.id, bsc.pricePerDay) " +
                                "FROM BoxStorageCar bsc",
                        OccupiedBoxDto.class)
                .getResultList();
    }

    public String getHtmlReport() {
        List<Object[]> results = Box.getEntityManager().createQuery(
                "SELECT b.name, COUNT(bsc.car.id) " +
                        "FROM BoxStorageCar bsc " +
                        "JOIN bsc.car c " +
                        "JOIN c.brand b " +
                        "GROUP BY b.name " +
                        "ORDER BY COUNT(bsc.car.id) DESC",
                Object[].class
        ).setMaxResults(5).getResultList();

        long total = results.stream().mapToLong(row -> (Long) row[1]).sum();

        StringBuilder html = new StringBuilder();
        html.append("<!doctype html>\n")
                .append("<html lang=\"en\">\n")
                .append("  <head>\n")
                .append("    <meta charset=\"UTF-8\" />\n")
                .append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n")
                .append("    <title>Top 5 Brands Report</title>\n")
                .append("  </head>\n")
                .append("  <body>\n")
                .append("    <h1>Top 5 Most Used Brands</h1>\n")
                .append("    <svg viewBox=\"0 0 400 400\" width=\"400\" height=\"400\">\n");

        String[] colors = {"#FF6384", "#36A2EB", "#FFCE56", "#4BC0C0", "#9966FF"};
        double currentAngle = 0;
        int i = 0;

        for (Object[] row : results) {
            String brandName = (String) row[0];
            long count = (Long) row[1];
            double percentage = (count * 100.0) / total;
            double sliceAngle = (count * 360.0) / total;

            double startAngle = currentAngle;
            double endAngle = currentAngle + sliceAngle;
            currentAngle = endAngle;

            double startRad = Math.toRadians(startAngle);
            double endRad = Math.toRadians(endAngle);

            double x1 = 200 + 150 * Math.cos(startRad);
            double y1 = 200 + 150 * Math.sin(startRad);
            double x2 = 200 + 150 * Math.cos(endRad);
            double y2 = 200 + 150 * Math.sin(endRad);

            int largeArc = sliceAngle > 180 ? 1 : 0;

            html.append("      <path d=\"M200,200 L")
                    .append(String.format("%.2f", x1)).append(",")
                    .append(String.format("%.2f", y1)).append(" A150,150 0 ")
                    .append(largeArc).append(",1 ")
                    .append(String.format("%.2f", x2)).append(",")
                    .append(String.format("%.2f", y2)).append(" Z\" ")
                    .append("fill=\"").append(colors[i]).append("\" />\n");

            double midAngle = Math.toRadians(startAngle + sliceAngle / 2);
            double labelX = 200 + 110 * Math.cos(midAngle);
            double labelY = 200 + 110 * Math.sin(midAngle);

            html.append("      <text x=\"").append(String.format("%.2f", labelX))
                    .append("\" y=\"").append(String.format("%.2f", labelY))
                    .append("\" text-anchor=\"middle\" dominant-baseline=\"middle\" ")
                    .append("font-size=\"10\" fill=\"white\">")
                    .append(String.format("%.1f", percentage)).append("%</text>\n");

            i++;
        }

        html.append("    </svg>\n")
                .append("    <table>\n")
                .append("      <tr><th>Brand</th><th>Usage Count</th><th>Percentage</th></tr>\n");

        i = 0;
        for (Object[] row : results) {
            String brandName = (String) row[0];
            long count = (Long) row[1];
            double percentage = (count * 100.0) / total;

            html.append("      <tr>")
                    .append("<td><span style=\"display:inline-block;width:12px;height:12px;background:")
                    .append(colors[i]).append(";\"></span> ").append(brandName).append("</td>")
                    .append("<td>").append(count).append("</td>")
                    .append("<td>").append(String.format("%.1f", percentage)).append("%</td>")
                    .append("</tr>\n");
            i++;
        }

        html.append("    </table>\n")
                .append("  </body>\n")
                .append("</html>");

        return html.toString();
    }
}